package didameetings.server;

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import didameetings.util.PhaseOneResponseProcessor;
import didameetings.util.PhaseTwoResponseProcessor;
import io.grpc.ManagedChannel;

public class MainLoop implements Runnable {
    DidaMeetingsServerState server_state;

    private boolean has_work;
    private int next_log_entry;
    private int new_run;
    private ExecutorService executor;
    private Hashtable<Integer, Integer> phase_one_values;
    private int max_phase_one_entry = -1;

    public MainLoop(DidaMeetingsServerState state) {
        this.server_state = state;
        this.next_log_entry = -1;
        this.new_run = 0;
        executor = Executors.newFixedThreadPool(8);
        phase_one_values = new Hashtable<Integer, Integer>();
    }

    public void run() {
        while (true) {
            synchronized (this) {
                while (this.new_run < 1) {
                    try {
                        wait();
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }
                }
                this.next_log_entry++;
                System.out.println("Waking up to process log entry " + this.next_log_entry);
            }

            // create a new thread when a command arrives(one per command)
            this.executor.submit(() -> this.processEntry(this.next_log_entry));

            synchronized (this) {
                this.new_run--;
            }
        }
    }

    // wake for when a client sends a request
    public synchronized void wakeup_newcommand() {
        this.has_work = true;
        this.new_run++;
        notifyAll();
    }

    // wake up for the new ballot and learn
    public synchronized void wakeup() {
        this.has_work = true;
        notifyAll();
    }

    public void leaderProcess(int entry_number, PaxosInstance next_entry) {

        while (!next_entry.decided) {
            int ballot = this.server_state.getCurrentBallot();
            int completed_ballot = this.server_state.getCompletedBallot();
            List<Integer> acceptors = this.server_state.scheduler.acceptors(ballot);
            int n_acceptors = acceptors.size();

            System.out.println(
                    "Processing log entry with number "
                            + entry_number
                            + " with current ballot = "
                            + ballot
                            + " and completed ballot = "
                            + completed_ballot);

            if ((ballot > -1) && (this.server_state.scheduler.leader(ballot) == this.server_state.my_id)) {

                boolean ballot_aborted = false;

                synchronized (this) {
                    // Paxos Phase One
                    if (!this.server_state.isLeaderStable()) {
                        System.out.println("Going to run paxos phase 1");

                        // send phase1
                        DidaMeetingsPaxos.PhaseOneRequest.Builder phase_one_request_builder = DidaMeetingsPaxos.PhaseOneRequest
                                .newBuilder();

                        int firstUndecidedInstance = this.server_state.findMaxDecidedInstance() + 1;
                        phase_one_request_builder.setInstance(firstUndecidedInstance);
                        phase_one_request_builder.setRequestballot(ballot);

                        DidaMeetingsPaxos.PhaseOneRequest phase_one_request = phase_one_request_builder.build();
                        System.out.println("Going to send phase 1 " + phase_one_request);

                        int low_ballot = Math.max(completed_ballot, 0);
                        int high_ballot = ballot;
                        List<Integer> combinedAcceptors = this.server_state.scheduler.acceptorsinrange(low_ballot,
                                high_ballot); // see if previous acceptors are needed
                        int n_combinedAcceptors = combinedAcceptors.size(); // size of all the acceptors

                        PhaseOneResponseProcessor phase_one_processor = new PhaseOneResponseProcessor(
                                this.server_state.scheduler, low_ballot, high_ballot);

                        ArrayList<DidaMeetingsPaxos.PhaseOneReply> phase_one_responses = new ArrayList<DidaMeetingsPaxos.PhaseOneReply>();
                        GenericResponseCollector<DidaMeetingsPaxos.PhaseOneReply> phase_one_collector = new GenericResponseCollector<DidaMeetingsPaxos.PhaseOneReply>(
                                phase_one_responses, n_combinedAcceptors, phase_one_processor);

                        for (int i = 0; i < n_combinedAcceptors; i++) {
                            CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply> phase_one_observer = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseOneReply>(
                                    phase_one_collector);
                            this.server_state.async_stubs[combinedAcceptors.get(i)].phaseone(
                                    phase_one_request, phase_one_observer);
                        }

                        phase_one_collector.waitUntilDone();
                        if (!phase_one_processor.getAccepted()) {
                            ballot_aborted = true;
                            int maxballot = phase_one_processor.getMaxballot();

                            this.server_state.setCurrentBallot(maxballot); // discover that it isn't leader anymore
                        } else {
                            this.server_state.setLeaderStable(true);

                            phase_one_values = fillRepeatedValuesFromLesserBallotsWithNOOPs(
                                    phase_one_processor.getValues(), phase_one_processor.getValballots());
                            phase_one_values = fillInPreviousUndecidedInstancesWithNoops(phase_one_values,
                                    firstUndecidedInstance);

                            // When every entry seen in phase 1 is decided, this ballot is completed.
                            if (!phase_one_values.isEmpty()) max_phase_one_entry = Collections.max(phase_one_values.keySet());

                            // New leader, set seen commands as picked...
                            this.server_state.req_history.clearPicked();
                            phase_one_values.forEach((_, command) -> {
                                this.server_state.req_history.tryPick(command);
                            });

                        }

                        System.out.println(
                                "Paxos phase 1 ended with aborted = "
                                        + ballot_aborted
                                        + " and max ballot = "
                                        + phase_one_processor.getMaxballot()
                                        + " and value "
                        /* + phase_two_value */);

                    }
                }

                // Get value for proposing
                int phase_two_value = -1;
                if (!ballot_aborted) {

                    if (phase_one_values.containsKey(entry_number)) {
                        // Command must already be picked
                        phase_two_value = phase_one_values.get(entry_number);
                        System.out.println("There's key from phase 1: command -> " + phase_two_value);
                    } else {
                        // Get and pick a unpicked pending command
                        RequestRecord request_record = this.server_state.req_history.getUnpickedPending();
                        // Make sure request isn't null
                        synchronized (this) {
                            while (request_record == null) {
                                // Must check i
                                System.out.println("Record not available!");
                                try {
                                    wait();
                                } catch (InterruptedException e) {
                                    e.printStackTrace();
                                }
                                request_record = this.server_state.req_history.getIfPending(phase_two_value);
                            }
                        }
                        phase_two_value = request_record.getId();
                        System.out.println("There's no key from phase 1: command -> " + phase_two_value);
                    }
                }

                // Paxos Phase Two
                if (!ballot_aborted) {
                    System.out.println("I am the leader for request with id " + phase_two_value);

                    System.out.println("Going to run paxos phase 2");

                    // send phase2
                    DidaMeetingsPaxos.PhaseTwoRequest.Builder phase_two_request = DidaMeetingsPaxos.PhaseTwoRequest
                            .newBuilder();
                    phase_two_request.setInstance(entry_number);
                    phase_two_request.setRequestballot(ballot);
                    phase_two_request.setValue(phase_two_value);

                    int quorum = this.server_state.scheduler.quorum(ballot);
                    PhaseTwoResponseProcessor phase_two_processor = new PhaseTwoResponseProcessor(quorum);

                    System.out.println(
                            "Calling peers with phase_two_request = " + phase_two_request);
                    ArrayList<DidaMeetingsPaxos.PhaseTwoReply> phase_two_responses = new ArrayList<DidaMeetingsPaxos.PhaseTwoReply>();
                    GenericResponseCollector<DidaMeetingsPaxos.PhaseTwoReply> phase_two_collector = new GenericResponseCollector<DidaMeetingsPaxos.PhaseTwoReply>(
                            phase_two_responses, n_acceptors, phase_two_processor);
                    for (int i = 0; i < n_acceptors; i++) {
                        CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply> phase_two_observer = new CollectorStreamObserver<DidaMeetingsPaxos.PhaseTwoReply>(
                                phase_two_collector);
                        this.server_state.async_stubs[acceptors.get(i)].phasetwo(
                                phase_two_request.build(), phase_two_observer);
                    }

                    System.out.println("Waiting for responses...");
                    phase_two_collector.waitUntilDone();
                    if (!phase_two_processor.getAccepted()) {
                        ballot_aborted = true;
                        this.server_state.setCurrentBallot(phase_two_processor.getMaxballot());
                        this.server_state.req_history.unpick(phase_two_value);
                    }
                    System.out.println(
                            "Paxos phase 2 ended with ballot_aborted = " + ballot_aborted);
                }

                // After phase2
                if (!ballot_aborted) {
                    // read phase has occured no need to read the previous ballot
                    next_entry.command_id = phase_two_value;
                    next_entry.decided = true;
                }
            }

            if (!next_entry.decided) {
                System.out.println("Entry not decided: waiting");
                synchronized (this) {
                    this.has_work = false;
                    while (!this.has_work) {
                        try {
                            wait();
                        } catch (InterruptedException e) {
                        }
                    }
                }
            }
        }

    }

    public void processEntry(int entry_number) {

        PaxosInstance next_entry = this.server_state.paxos_log.testAndSetEntry(entry_number);

        // Make sure this entry is decided
        leaderProcess(entry_number, next_entry);

        System.out.println(
                "Log entry with number "
                        + this.next_log_entry
                        + " has been decided with command id = "
                        + next_entry.command_id);

        // Make sure previous paxos instance exists and has been processed
        PaxosInstance previous_instance = this.server_state.paxos_log.getEntry(entry_number - 1);

        while (entry_number != 0 && (previous_instance == null || !previous_instance.processed)) {
            System.out.println("Previous paxos instance is not on log or not processed yet.");
            synchronized (this) {
                try {
                    wait();
                } catch (InterruptedException e) {
                }
            }
        }

        // If i am leader and state from previous ballots is fully replicated, update
        // completed ballot
        int ballot = this.server_state.getCurrentBallot();
        if (entry_number >= max_phase_one_entry
                && this.server_state.scheduler.leader(ballot) == this.server_state.my_id) {
            this.server_state.setCompletedBallot(ballot);
        }

        System.out.println("AAAAA");

        RequestRecord request_record = this.server_state.req_history.getIfPending(next_entry.getCommandId());

        // if I receive the paxos decision before the request
        while (request_record == null) {
            System.out.println("Record not available!");
            synchronized (this) {
                try {
                    wait();
                } catch (InterruptedException e) {
                }
            }
            request_record = this.server_state.req_history.getIfPending(next_entry.getCommandId());
        }

        // exec request in entry
        // System.out.println("Going to process command with id = " +
        // next_entry.command_id);

        DidaMeetingsCommand command = request_record.getRequest();
        boolean result = false;

        DidaMeetingsAction action = command.action();

        // System.out.println("Action = " + action);
        switch (action) {
            case DidaMeetingsAction.OPEN:
                System.out.println(
                        "It is an open request with id = "
                                + command.meetingId()
                                + " and max = "
                                + this.server_state.max_participants);
                result = this.server_state.meeting_manager.open(
                        command.meetingId(), this.server_state.max_participants);
                break;
            case DidaMeetingsAction.ADD:
                result = this.server_state.meeting_manager.addAndClose(
                        command.meetingId(), command.participantId(), entry_number);
                break;
            // case DidaMeetingsAction.TOPIC:
            //     // result = this.server_state.meeting_manager.setTopic(
            //             // command.meetingId(), command.participantId(), command.topicId(), entry_number);
            //     break;
            case DidaMeetingsAction.CLOSE:
                result = this.server_state.meeting_manager.close(command.meetingId());
                break;
            case DidaMeetingsAction.DUMP:
                this.server_state.meeting_manager.dump();
                result = true;
                break;
            case DidaMeetingsAction.NOOP:
                // solves the issue of having to wait for an operation of an instance whose
                // value was never agreed upon,
                // when we already have operations decided for following instances
                result = true;
                // Add run because otherwise entries would be permanently late
                this.new_run++;
                break;
            default:
                result = false;
                System.err.println("*** Unknown command ****");
                break;
        }

        // sending response
        System.out.println(
                "Setting response for command with id = "
                        + next_entry.command_id
                        + " with result = "
                        + result);
        request_record.setResponse(result);
        this.server_state.req_history.moveToProcessed(request_record.getId());
        this.server_state.paxos_log.getEntry(entry_number).processed = true;
    }

    Hashtable<Integer, Integer> fillRepeatedValuesFromLesserBallotsWithNOOPs(
            Hashtable<Integer, Integer> valuePerInstance, Hashtable<Integer, Integer> ballotPerInstance) {

        Map<Integer, Integer> maxBallotPerValue = new HashMap<>();
        valuePerInstance.forEach((instance, value) -> {
            Integer ballot = ballotPerInstance.get(instance);
            if (maxBallotPerValue.getOrDefault(value, Integer.MIN_VALUE) < ballot) {
                maxBallotPerValue.put(value, ballot);
            }
        });

        valuePerInstance.forEach((instance, value) -> {
            if (maxBallotPerValue.getOrDefault(value, Integer.MIN_VALUE) > ballotPerInstance.get(instance)) {
                valuePerInstance.put(instance, -1);
            }
        });

        return valuePerInstance;
    }

    Hashtable<Integer, Integer> fillInPreviousUndecidedInstancesWithNoops(Hashtable<Integer, Integer> valuePerInstance,
            int firstUndecidedInstance) {

        int maxReturnedInstance = Integer.MIN_VALUE;

        for (Integer instance : valuePerInstance.keySet()) {
            maxReturnedInstance = Math.max(maxReturnedInstance, instance);
        }

        for (int i = firstUndecidedInstance; i < maxReturnedInstance; i++) {

            if (!valuePerInstance.containsKey(i)) {
                valuePerInstance.put(i, -1);
            }
        }

        return valuePerInstance;
    }

}
