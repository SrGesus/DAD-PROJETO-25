package didameetings.server;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import didameetings.DidaMeetingsPaxosServiceGrpc;
import didameetings.configs.ConfigurationScheduler;
import didameetings.core.MeetingManager;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;

public class DidaMeetingsServerState {
    int max_participants;
    MeetingManager meeting_manager;
    ConfigurationScheduler scheduler;
    int base_port;
    int my_id;
    RequestHistory req_history;
    PaxosLog paxos_log;

    List<Integer> all_participants;
    int n_participants;
    String[] targets;
    ManagedChannel[] channels;
    DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub[] async_stubs;
    Server server;

    private int current_ballot;
    private int completed_ballot;
    private int debug_mode;
    private boolean freezed = false;
    private boolean delayed = false;
    private boolean doNotNotifyLearners = false;
    private boolean leader_stable = false;
    private int first_clean_instance = -1;
    private int last_clean_instance = -1;
    private static final int MAX_DELAY = 5000;

    MainLoop main_loop;
    Thread main_loop_worker;

    public DidaMeetingsServerState(int port, int myself, char schedule, int max) {
        this.max_participants = max;
        this.meeting_manager = new MeetingManager();
        this.scheduler = new ConfigurationScheduler(schedule);
        this.base_port = port;
        this.my_id = myself;
        this.debug_mode = 0;
        this.current_ballot = 0;
        this.completed_ballot = -1;
        this.req_history = new RequestHistory();
        this.paxos_log = new PaxosLog();
        this.main_loop = new MainLoop(this);

        // init comms
        this.all_participants = this.scheduler.allparticipants();
        this.n_participants = all_participants.size();

        this.targets = new String[this.n_participants];
        for (int i = 0; i < this.n_participants; i++) {
            int target_port = this.base_port + all_participants.get(i);
            this.targets[i] = new String();
            this.targets[i] = "localhost:" + target_port;
            System.out.printf("targets[%d] = %s%n", i, targets[i]);
        }

        this.channels = new ManagedChannel[this.n_participants];
        for (int i = 0; i < this.n_participants; i++)
            this.channels[i] =
                    ManagedChannelBuilder.forTarget(this.targets[i]).usePlaintext().build();

        this.async_stubs =
                new DidaMeetingsPaxosServiceGrpc.DidaMeetingsPaxosServiceStub[this.n_participants];
        for (int i = 0; i < this.n_participants; i++)
            this.async_stubs[i] = DidaMeetingsPaxosServiceGrpc.newStub(this.channels[i]);

        // start worker
        this.main_loop_worker = new Thread(main_loop);
        this.main_loop_worker.start();
    }

    public synchronized int getCurrentBallot() {
        return this.current_ballot;
    }

    public synchronized void setCurrentBallot(int ballot) {
        if (ballot > this.current_ballot) {
            this.current_ballot = ballot;
            this.setLeaderStable(false);
        }
    }

    public synchronized int getCompletedBallot() {
        return this.completed_ballot;
    }


    public int findMaxDecidedBallot() {
        int ballot = -1;
        int length = this.paxos_log.length();

        for (int i = 0; i < length; i++) {
            PaxosInstance entry = this.paxos_log.getEntry(i);
            if (entry == null) return ballot;
            if (!entry.decided) return ballot;
            else if (entry.accept_ballot > ballot) ballot = entry.accept_ballot;
        }
        return ballot;
    }

    // Returns the highest instance number that is decided
    public int findMaxDecidedInstance() {
        int instance = -1;
        int i = 0;
        PaxosInstance entry = this.paxos_log.getEntry(i);
        while (entry != null && entry.decided) {
            i ++;
            instance ++;
            entry = this.paxos_log.getEntry(i);
        }
        return instance;
    }

    public int findMaxKnownInstance() {
        return this.paxos_log.getMaxStarted();
    }


    public synchronized void updateCompletedBallot(int ballot) {
        // WARNING: THIS ONLY WORKS FOR CONFIGURATIONS WHERE THERE IS NO NEED FOR
        // STATE-TRANSFER!!!!!
        // NEEDS TO BE UPDATE FOR THE PROJECT

        ballot = this.findMaxDecidedBallot();
        if (ballot > this.completed_ballot) this.completed_ballot = ballot;
        this.notifyAll();
    }

    public synchronized void setCompletedBallot(int ballot) {
        if (ballot > this.completed_ballot) this.completed_ballot = ballot;
        this.notifyAll();
    }

    public synchronized int waitForCompletedBallot(int ballot) {
        while (this.completed_ballot < ballot) {
            try {
                wait();
            } catch (InterruptedException e) {
            }
        }
        return this.completed_ballot;
    }

    public synchronized int getDebugMode() {
        return this.debug_mode;
    }

    public synchronized void setDebugMode(int mode) {
        this.debug_mode = mode;
        switch (mode) {
            case 2:
                this.freezed = true;
                break;
            case 3:
                this.freezed = false;
                break;
            case 4:
                this.delayed = true;
                break;
            case 5:
                this.delayed = false;
                break;
            case 6:
                this.doNotNotifyLearners = true;
                break;
            case 7:
                this.doNotNotifyLearners = false;
                break;
            default:
                // No action for other modes
                return;
        }
        notifyAll(); // Notify others of debug mode change
    }

    public synchronized boolean getFreezed() {
        return this.freezed;
    }

    public synchronized boolean getDelayed() {
        return this.delayed;
    }

    public synchronized boolean getDoNotNotifyLearners() {
        return this.doNotNotifyLearners;
    }

    public void delayBeforeRequest() {
        try {
            synchronized (this) {
                while (getFreezed()) wait();
            }
            if (getDelayed()) {
                int delay = ThreadLocalRandom.current().nextInt(MAX_DELAY);
                Thread.sleep(delay);
            }
        } catch (InterruptedException e) {
            // This thread should never be interrupted so just dump it
            e.printStackTrace();
        }
    }

    public synchronized void setServer(Server server) {
        this.server = server;
    }

    public synchronized boolean isLeaderStable() {
        return this.leader_stable;
    }

    public synchronized void setLeaderStable(boolean stable) {
        this.leader_stable = stable;
    }

    public synchronized void setFirstClean(int first) {
        this.first_clean_instance = first;
    }

    public synchronized void setLastClean(int last) {
        this.last_clean_instance = last;
    }

    public synchronized int getFirstClean() {
        return this.first_clean_instance;
    }

    public synchronized int getLastClean() {
        return this.last_clean_instance;
    }
}
