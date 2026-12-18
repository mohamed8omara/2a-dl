package com.a2.a2dl;

/** One named queue: its own concurrency, its own network rule, and when it starts. */
public class Queues {

    public long id;
    public String name = "";
    public int concurrency = 1;
    public boolean wifiOnly;
    /** 0 means «الآن»; anything else is the time the queue is allowed to start. */
    public long startAt;
    public int position;

    public boolean startsNow() {
        return startAt <= 0 || startAt <= System.currentTimeMillis();
    }
}
