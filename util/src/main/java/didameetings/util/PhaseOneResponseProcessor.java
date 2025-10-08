package didameetings.util;

import java.util.ArrayList;
import java.util.Hashtable;

import didameetings.DidaMeetingsPaxos;
import didameetings.DidaMeetingsPaxos.Instance;
import didameetings.configs.ConfigurationScheduler;

public class PhaseOneResponseProcessor
        extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseOneReply> {
    private boolean accepted = false;
    private int promise_low_config_replies = 0;
    private int promise_high_config_replies = 0;

    private Hashtable<Integer, Integer> values;
    private Hashtable<Integer, Integer> valballots;

    private int maxballot = -1;

    private int low_ballot;
    private int high_ballot;

    private ConfigurationScheduler scheduler;

    public PhaseOneResponseProcessor(ConfigurationScheduler s, int l, int h) {
        // System.out.println("Phase 1 processor constructor with low_ballot =" + l + "
        // high_ballot
        // = " + h);
        this.low_ballot = l;
        this.high_ballot = h;

        this.scheduler = s;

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
        if (this.low_ballot >= 2){
            this.promise_low_config_replies = 2;
        }
        if(this.high_ballot < 2){
            this.promise_high_config_replies = 3;
        }
        if(this.scheduler.isacceptor(reply.getServerid(), low_ballot)){
            this.promise_low_config_replies++;
        } 
        if(this.scheduler.isacceptor(reply.getServerid(), high_ballot)){
            this.promise_high_config_replies++;
        }

        System.out.println("Phase 1 reply: " + reply);
        System.out.println("Phase 1 promise for high replies: " + this.promise_high_config_replies);
        System.out.println("Phase 1 promise for low replies: " + this.promise_low_config_replies);


        // in case of an unack
        if (!reply.getAccepted()) {
            // update the ballot number we are in, since we got an unack
            // this node has to know it will not be the leader anymore
            this.accepted = false;
            this.maxballot = Math.max(reply.getMaxballot(), maxballot);
            return true; // MARK AS DONE & ABORT
        }
        System.out.println("c");

        System.out.println("Instances: " + reply.getInstancesList().toString());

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
        
        boolean hasQuorum = false;
        if(this.promise_high_config_replies >= 3 && this.promise_low_config_replies >=2){
            hasQuorum = true;
        }

        // check if we have enough ack promise replies
        if (hasQuorum) {
            System.out.println("e");
            this.accepted = true;
        }

        // mark as done once we get a majority of responses
        return hasQuorum;
    }

}
