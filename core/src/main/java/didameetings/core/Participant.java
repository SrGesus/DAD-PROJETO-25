package didameetings.core;

import java.util.*;

public class Participant {
    private int id;
    private int topic;
    int instance_nb;

    public Participant(int id, int instance_nb) {
        this.id = id;
        this.instance_nb = instance_nb;
        this.topic = -1;
    }

    public int getId() {
        return this.id;
    }

    public int getTopic() {
        return this.topic;
    }

    public void setTopic(int topic) {
        if (topic > this.topic) this.topic = topic;
    }
}
