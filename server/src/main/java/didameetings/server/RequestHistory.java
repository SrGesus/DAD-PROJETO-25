package didameetings.server;

import java.util.Enumeration;
import java.util.HashSet;
import java.util.Hashtable;

public class RequestHistory {
    private Hashtable<Integer, RequestRecord> pending;
    private Hashtable<Integer, RequestRecord> processed;
    private HashSet<Integer> picked;
    RequestRecord noop;

    public RequestHistory() {
        this.pending = new Hashtable<Integer, RequestRecord>();
        this.processed = new Hashtable<Integer, RequestRecord>();
        this.picked = new HashSet<>();
        this.noop = new RequestRecord(-1, new DidaMeetingsCommand(DidaMeetingsAction.NOOP));
    }

    public synchronized RequestRecord getIfPending(int requestid) {
        if (requestid == -1) {
            return noop;
        }
        return this.pending.get(requestid);
    }

    public synchronized Boolean tryPick(int requestid) {
        if (this.picked.contains(requestid)) {
            return false; // Fail, already picked
        } else {
            this.picked.add(requestid);
            return true;
        }
    }

    public synchronized void unpick(int requestid) {
        this.picked.remove(requestid);
    }

    public synchronized void clearPicked() {
        this.picked.clear();
    }

    // Get first pending that is not picked
    public synchronized RequestRecord getUnpickedPending() {
        Enumeration<Integer> pendingids = this.pending.keys();

        while (pendingids.hasMoreElements()) {
            RequestRecord next = this.pending.get(pendingids.nextElement());
            // Return unpicked, and pick it
            if (tryPick(next.getId())) {
                return next;
            }
        }
        return null;
    }

    public synchronized RequestRecord getIfProcessed(int requestid) {
        if (requestid == -1) {
            return noop;
        }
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
        if (requestid == -1) {
            return;
        }
        Integer id = requestid;

        this.pending.put(id, record);
    }

    public synchronized RequestRecord moveToProcessed(int requestid) {
        if (requestid == -1) {
            return noop;
        }
        Integer id = requestid;
        RequestRecord record = this.pending.remove(id);
        this.processed.put(id, record);
        return record;
    }

    public String toString() {
        return pending.toString();
    }
}
