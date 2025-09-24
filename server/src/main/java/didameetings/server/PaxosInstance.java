package didameetings.server;

public class PaxosInstance {
    int instance_nb;
    int command_id = 0;
    int read_ballot = -1;
    int write_ballot = -1;
    int accept_ballot = -1;
    int n_accepts = 0;
    boolean decided = false;
    boolean value_is_locked = false;

    public PaxosInstance() {}

    public PaxosInstance(int id) {
        this.instance_nb = id;
    }

    public PaxosInstance(int id, int ballot) {
        this.instance_nb = id;
        this.read_ballot = ballot;
    }

    public synchronized int getCommandId() {
        return this.command_id;
    }
}
