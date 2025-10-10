package didameetings.configs;

import java.util.*;

public class ScheduleA extends Schedule {
    private List<Integer> all_participants = Arrays.asList(0, 1, 2);
    private List<Integer> all_learners = Arrays.asList(0, 1, 2);
    private List<Integer> all_acceptors = Arrays.asList(0, 1, 2);

    public ScheduleA() {}

    public List<Integer> learners(int ballot) {
        return this.all_learners;
    }

    public List<Integer> acceptors(int ballot) {
        return this.all_acceptors;
    }

    public boolean isacceptor(int node, int ballot) {
        return this.all_acceptors.contains(node);
    }

    public List<Integer> acceptorsinrange(int low_ballot, int high_ballot) {
        return this.all_acceptors;
    }

    public List<Integer> allparticipantsinballot(int ballot) {
        return this.all_participants;
    }

    public List<Integer> allparticipants() {
        return this.all_participants;
    }

    public Integer leader(int ballot) {
        return ballot % 3;
    }

    public Integer quorum(int ballot) {
        return 2;
    }

    public Map<Integer, List<Integer>> acceptorsByBallot(int low_ballot, int high_ballot) {
        return Map.of(low_ballot, this.all_acceptors);
    }
}
