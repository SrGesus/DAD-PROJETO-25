package didameetings.util;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxos.Instance;
import didameetings.configs.ConfigurationScheduler;

public class PhaseOneResponseProcessor
        extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseOneReply> {
    private boolean accepted = false;

    List<Integer> promises = new ArrayList<>();

    private Hashtable<Integer, Integer> values;
    private Hashtable<Integer, Integer> valballots;

    private int maxballot = -1;

    private Map<Integer, List<Integer>> acceptors;

    private ConfigurationScheduler scheduler;

    public PhaseOneResponseProcessor(ConfigurationScheduler s, int l, int h) {
        // System.out.println("Phase 1 processor constructor with low_ballot =" + l + "
        // high_ballot
        // = " + h);

        this.scheduler = s;

        acceptors = this.scheduler.acceptorsByBallot(l, h);

        this.values = new Hashtable<>();
        this.valballots = new Hashtable<>();
    }

    public boolean getAccepted() {
        return this.accepted;
    }

    public Hashtable<Integer, Integer> getValues() {
        return this.values;
    }

    public Hashtable<Integer, Integer> getValballots() {
        return this.valballots;
    }

    public int getMaxballot() {
        return this.maxballot;
    }

    public synchronized boolean onNext(
            ArrayList<DidaMeetingsPaxos.PhaseOneReply> replies,
            DidaMeetingsPaxos.PhaseOneReply reply) {

        // refuse to proceed when read is unacked
        // refuse to proceed when there is a bigger read ballot when compared to my
        // current ballot number

        // using replies.size() instead might also work

        this.promises.add(reply.getServerid());

        System.out.println("Phase 1 reply: " + reply.getInstancesList());
        System.out.println("Phase 1 promises: " + this.promises);
        System.out.println("Phase 1 acceptors: " + this.acceptors);

        // in case of an unack
        if (!reply.getAccepted()) {
            // update the ballot number we are in, since we got an unack
            // this node has to know it will not be the leader anymore
            this.accepted = false;
            this.maxballot = Math.max(reply.getMaxballot(), maxballot);
            return true; // MARK AS DONE & ABORT
        }
        // System.out.println("Instances: " + reply.getInstancesList().toString());

        for (Instance instance : reply.getInstancesList()) {
            if (this.values.containsKey(instance.getInstance())) {
                if (this.valballots.get(instance.getInstance()) > instance.getValballot()) {
                    this.values.put(instance.getInstance(), instance.getValue());
                    this.valballots.put(instance.getInstance(), instance.getValballot());
                }
            } else {
                // New stuff
                if (instance.getValballot() >= 0) {
                    this.values.put(instance.getInstance(), instance.getValue());
                    this.valballots.put(instance.getInstance(), instance.getValballot());
                }
            }
        }

        boolean hasQuorum = scheduler.hasQuorum(acceptors, promises);

        // check if we have enough ack promise replies
        if (hasQuorum) {
            this.accepted = true;
        }

        // mark as done once we get a majority of responses
        return hasQuorum;
    }

}
