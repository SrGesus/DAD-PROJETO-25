package didameetings.server;

import java.util.Enumeration;
import java.util.Hashtable;

public class RequestHistory {
    private Hashtable<Integer, RequestRecord> pending;
    private Hashtable<Integer, RequestRecord> processed;

    public RequestHistory() {
        this.pending = new Hashtable<Integer, RequestRecord>();
        this.processed = new Hashtable<Integer, RequestRecord>();
    }

    public synchronized RequestRecord getIfPending(int requestid) {
        Integer id = requestid;
        return this.pending.get(id);
    }

    public synchronized RequestRecord getFirstPending() {
        Enumeration<Integer> pendingids = this.pending.keys();

        while (pendingids.hasMoreElements()) {
            RequestRecord next = this.pending.get(pendingids.nextElement());
            if (!next.getPicked()) {
                next.setPicked(true);
                return next;
            }
        }
        return null;
    }

    public synchronized RequestRecord getIfProcessed(int requestid) {
        Integer id = requestid;
        return this.processed.get(id);
    }

    public synchronized RequestRecord getIfExists(int requestid) {
        RequestRecord record;
        Integer id = requestid;

        record = this.pending.get(id);
        if (record == null) record = this.processed.get(id);
        return record;
    }

    public synchronized void addToPending(int requestid, RequestRecord record) {
        Integer id = requestid;

        this.pending.put(id, record);
    }

    public synchronized RequestRecord moveToProcessed(int requestid) {
        Integer id = requestid;
        RequestRecord record = this.pending.remove(id);
        this.processed.put(id, record);
        return record;
    }

    public synchronized boolean idProcessed(int requestid) {
        RequestRecord record;
        Integer id = requestid;

        record = this.processed.get(id);
        return record != null;
    }
}
