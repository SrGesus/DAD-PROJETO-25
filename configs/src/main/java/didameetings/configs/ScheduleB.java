package didameetings.configs;

import java.util.*;

public class ScheduleB extends Schedule {
    private List<Integer> all_participants = Arrays.asList(0, 1, 2, 3, 4, 5);
    private List<Integer> all_learners = Arrays.asList(0, 1, 2, 3, 4, 5);
    private List<Integer> acceptors_start = Arrays.asList(0, 1, 2);
    private List<Integer> acceptors_end = Arrays.asList(1, 2, 3, 4, 5);
    private List<Integer> acceptors_all = Arrays.asList(0, 1, 2, 3, 4, 5);

    public ScheduleB() {}

    public List<Integer> learners(int ballot) {
        return this.all_learners;
    }

    public List<Integer> acceptors(int ballot) {
        if (ballot < 2) return this.acceptors_start;
        else return this.acceptors_end;
    }

    public List<Integer> acceptorsinrange(int low_ballot, int high_ballot) {
        if (high_ballot < 2) return this.acceptors_start;
        else if (low_ballot >= 2) return this.acceptors_end;
        else return this.acceptors_all;
    }

    public List<Integer> allparticipantsinballot(int ballot) {
        return this.all_participants;
    }

    public List<Integer> allparticipants() {
        return this.all_participants;
    }

    public boolean isacceptor(int node, int ballot) {
        if (ballot < 2) return this.acceptors_start.contains(node);
        else return this.acceptors_end.contains(node);
    }

    public Integer leader(int ballot) {
        if (ballot < 2) return ballot;
        else if (ballot < 5) return ballot + 1;
        else return 5;
    }

    public Integer quorum(int ballot) {
        if (ballot < 2) return 2;
        else return 3;
    }

    public Map<Integer, List<Integer>> acceptorsByBallot(int low_ballot, int high_ballot) {
        Map<Integer, List<Integer>> acceptors = new TreeMap<>();
        if (low_ballot < 2) acceptors.put(low_ballot, this.acceptors_start);
        if (high_ballot >= 2) acceptors.put(high_ballot, this.acceptors_end);
        return acceptors;
    }
}
