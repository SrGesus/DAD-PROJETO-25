package didameetings.util;

import didameetings.DidaMeetingsPaxos;
import didameetings.configs.ConfigurationScheduler;
import java.util.ArrayList;

public class PhaseOneBogusProcessor
        extends GenericResponseProcessor<DidaMeetingsPaxos.PhaseOneReply> {
    private boolean accepted = true;
    private int promise_replies = 0;

    private int value = -1;
    private int valballot = -1; // write ballot
    private int maxballot = -1;

    private int low_ballot;
    private int high_ballot;

    private ConfigurationScheduler scheduler;

    public PhaseOneBogusProcessor(ConfigurationScheduler s, int l, int h) {
        // System.out.println("Phase 1 processor constructor with low_ballot =" + l + " high_ballot
        // = " + h);
        this.low_ballot = l;
        this.high_ballot = h;

        this.scheduler = s;
    }

    public boolean getAccepted() {
        return this.accepted;
    }

    public int getValue() {
        return this.value;
    }

    public int getValballot() {
        return this.valballot;
    }

    public int getMaxballot() {
        return this.maxballot;
    }

    public synchronized boolean onNext(
            ArrayList<DidaMeetingsPaxos.PhaseOneReply> replies,
            DidaMeetingsPaxos.PhaseOneReply reply) {

        //refuse to proceed when read is unacked
        //refuse to proceed when there is a bigger read ballot when compared to my current ballot number

        // using replies.size() instead might also work
        this.promise_replies++;

        // in case of an unack
        if (!reply.getAccepted()) {
            this.accepted = false;
            // update the ballot number we are in, since we got an unack
            // this node has to know it will not be the leader anymore
            this.maxballot = Math.max(reply.getMaxballot(), maxballot);
            return true; // DONE & ABORT
        }

        // track the value from the biggest ballot
        if (reply.getValballot() > this.valballot) {
            this.valballot = reply.getValballot();
            this.value = reply.getValue();
        }

        this.maxballot = reply.getMaxballot();

        // stop once we get a majority of responses
        return promise_replies <= scheduler.quorum(high_ballot);
    }
}
