package didameetings.server;

import java.util.Hashtable;
import java.util.Map;
import java.util.Set;

public class PaxosLog {
    private int max_started = -1;
    private int max_processed = -1;
    private Hashtable<Integer, PaxosInstance> log;

    public PaxosLog() {
        this.log = new Hashtable<Integer, PaxosInstance>();
    }

    public Set<Map.Entry<Integer, PaxosInstance>> getLogEntries() {
        return this.log.entrySet();
    }

    public synchronized int length() {
        return this.log.size();
    }

    public synchronized PaxosInstance getEntry(int position) {
        return this.log.get(position);
    }

    public synchronized PaxosInstance waitUntilProcessed(int position) {
        if (position < 0) {
            return null;
        }

        PaxosInstance instance = this.getEntry(position);
        
        while (instance == null || !instance.processed) {
            System.out.println("Previous paxos instance is not on log or not processed yet.");
            try {
                wait();
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            instance = this.getEntry(position);
        }

        return instance;
    }

    public synchronized void setProcessed(int position) {
        this.getEntry(position).processed = true;
        max_processed = position;
        notifyAll();
    }

    public synchronized int getMaxProcessed() {
        return max_processed;
    }

    public synchronized PaxosInstance testAndSetEntry(int position) {
        PaxosInstance entry = this.log.get(position);

        if (entry == null) {
            entry = new PaxosInstance(position);
            this.log.put(position, entry);
            if (position > max_started)
                max_started = position;
        }
        return entry;
    }

    public synchronized PaxosInstance testAndSetEntry(int position, int ballot) {
        PaxosInstance entry = this.log.get(position);

        if (entry == null) {
            entry = new PaxosInstance(position, ballot);
            this.log.put(position, entry);
            if (position > max_started)
                max_started = position;
        }
        return entry;
    }


    public synchronized int getMaxStarted() {
        return max_started;
    }
}
