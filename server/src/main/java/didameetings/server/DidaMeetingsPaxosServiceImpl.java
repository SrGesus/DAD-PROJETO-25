package didameetings.server;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.util.CollectorStreamObserver;
import didameetings.util.GenericResponseCollector;
import io.grpc.Context;
import io.grpc.stub.StreamObserver;
import java.util.*;

public class DidaMeetingsPaxosServiceImpl
        extends DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceImplBase {
    DidaMeetingsServerState server_state;

    public DidaMeetingsPaxosServiceImpl(DidaMeetingsServerState state) {
        this.server_state = state;
    }

    @Override
    public void phaseone(
            DidaMeetingsPaxos.PhaseOneRequest request,
            StreamObserver<DidaMeetingsPaxos.PhaseOneReply> responseObserver) {

        server_state.delayBeforeRequest();
        // System.out.println("Receive phase1 request: \n" + request);

        int instance = request.getInstance();
        int ballot = request.getRequestballot(); // read ballot

        // in case the current request's ballot is bigger or equal to the node's current
        // ballot
        boolean accepted = false;
        if (ballot >= this.server_state.getCurrentBallot()) {
            accepted = true;
            this.server_state.setCurrentBallot(ballot);
            // PaxosInstance entry = this.server_state.paxos_log.testAndSetEntry(instance, ballot);
            // entry.read_ballot = ballot;
        }

        // System.out.println("Instance = " + instance + " ballot = " + ballot + "
        // current_ballot =
        // " + this.server_state.getCurrentBallot() + " val = " + entry.command_id + "
        // entry.write_ballot = " +
        // valballot + " maxballot = " + maxballot + " accepted = " + accepted);

        DidaMeetingsPaxos.PhaseOneReply.Builder response_builder = DidaMeetingsPaxos.PhaseOneReply.newBuilder();
        response_builder.setInstance(instance);
        response_builder.setServerid(this.server_state.my_id);
        response_builder.setRequestballot(ballot);
        response_builder.setAccepted(accepted);

        response_builder.addAllInstances(
                this.server_state.paxos_log.getLogEntries().stream()
                        .filter((e) -> e.getKey() >= instance)
                        .map((e) -> didameetings.DidaMeetingsPaxos.Instance
                                .newBuilder()
                                .setInstance(e.getKey())
                                .setValue(e.getValue().command_id)
                                .setValballot(e.getValue().write_ballot)
                                .build())
                        .toList());

        System.out.println(this.server_state.paxos_log.getLogEntries());

        response_builder.setMaxballot(this.server_state.getCurrentBallot());

        DidaMeetingsPaxos.PhaseOneReply response = response_builder.build();
        // System.out.println("Sending phase1 response: " + response);

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    public void phasetwo(
            DidaMeetingsPaxos.PhaseTwoRequest request,
            StreamObserver<DidaMeetingsPaxos.PhaseTwoReply> responseObserver) {

        server_state.delayBeforeRequest();
        // System.out.println ("Receive phase two request: \n" + request);

        int instance = request.getInstance();
        int ballot = request.getRequestballot();
        int value = request.getValue();
        PaxosInstance entry = this.server_state.paxos_log.testAndSetEntry(instance);
        boolean accepted = false;
        int maxballot = ballot;

        if (ballot >= this.server_state.getCurrentBallot()) {
            accepted = true;
            synchronized (entry) {
                entry.command_id = value;
                entry.write_ballot = ballot;
            }
            this.server_state.setCurrentBallot(ballot);
        } else
            maxballot = this.server_state.getCurrentBallot();

        DidaMeetingsPaxos.PhaseTwoReply.Builder response_builder = DidaMeetingsPaxos.PhaseTwoReply.newBuilder();
        response_builder.setAccepted(accepted);
        response_builder.setInstance(instance);
        response_builder.setServerid(this.server_state.my_id);
        response_builder.setRequestballot(ballot);
        response_builder.setMaxballot(maxballot);

        DidaMeetingsPaxos.PhaseTwoReply response = response_builder.build();

        // System.out.println("Sending phase2 response: " + response);

        responseObserver.onNext(response);
        responseObserver.onCompleted();

        // Notify learners
        if (accepted && !this.server_state.getDoNotNotifyLearners()) {

            Context ctx = Context.current().fork();
            ctx.run(
                    () -> {
                        List<Integer> learners = this.server_state.scheduler.learners(ballot);
                        int n_targets = learners.size();

                        DidaMeetingsPaxos.LearnRequest.Builder learn_request_builder = DidaMeetingsPaxos.LearnRequest
                                .newBuilder();
                        learn_request_builder.setInstance(instance);
                        learn_request_builder.setValue(value);
                        learn_request_builder.setBallot(ballot);

                        DidaMeetingsPaxos.LearnRequest learn_request = learn_request_builder.build();

                        // System.out.println("Sending learn request: \n" + learn_request);

                        System.out.println(
                                "Paxos acceptor: going to notify learners for entry "
                                        + instance
                                        + " with timestamp "
                                        + ballot
                                        + " request = "
                                        + learn_request);
                        ArrayList<DidaMeetingsPaxos.LearnReply> learn_responses = new ArrayList<DidaMeetingsPaxos.LearnReply>();
                        GenericResponseCollector<DidaMeetingsPaxos.LearnReply> learn_collector = new GenericResponseCollector<DidaMeetingsPaxos.LearnReply>(
                                learn_responses, n_targets);
                        ;
                        for (int i = 0; i < n_targets; i++) {
                            CollectorStreamObserver<DidaMeetingsPaxos.LearnReply> learn_observer = new CollectorStreamObserver<DidaMeetingsPaxos.LearnReply>(
                                    learn_collector);
                            this.server_state.async_stubs[learners.get(i)].learn(
                                    learn_request, learn_observer);
                        }
                        // System.out.println("Learn request completed for instance = " + instance);
                    });
        }
    }

    @Override
    public void learn(
            DidaMeetingsPaxos.LearnRequest request,
            StreamObserver<DidaMeetingsPaxos.LearnReply> responseObserver) {

        server_state.delayBeforeRequest();
        // System.out.println("Receive learn request: \n" + request);

        int instance = request.getInstance();
        int ballot = request.getBallot();
        int value = request.getValue();

        synchronized (this) {
            PaxosInstance entry = this.server_state.paxos_log.testAndSetEntry(instance);

            // System.out.println("Paxos learner: learnin entry " + instance + " with
            // timestamp " +
            // ballot);

            this.server_state.setCurrentBallot(ballot);

            if (ballot == entry.accept_ballot) {
                entry.n_accepts++;
                System.out.println(
                        "Paxos learner for instance "
                                + instance
                                + " : number of accepts "
                                + entry.n_accepts);
                if (entry.n_accepts >= this.server_state.scheduler.quorum(ballot)) {
                    System.out.println("Paxos learner: waking up the main loop");
                    entry.decided = true;
                    this.server_state.main_loop.wakeup();
                }
            } else if (ballot > entry.accept_ballot) {
                System.out.println("Paxos learner for instance " + instance + " : resetting ");
                entry.command_id = value;
                entry.accept_ballot = ballot;
                entry.n_accepts = 1;
            }
        }

        DidaMeetingsPaxos.LearnReply.Builder response_builder = DidaMeetingsPaxos.LearnReply.newBuilder();
        response_builder.setInstance(instance);
        response_builder.setBallot(ballot);

        DidaMeetingsPaxos.LearnReply response = response_builder.build();

        // System.out.println("Sending learn response");

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}
