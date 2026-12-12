package voltgrid.demo;

import java.util.PriorityQueue;

/**
 * MEMBER 3 - PRODUCER-CONSUMER with wait() and notifyAll().
 * Driver threads (producers) put charging requests into a shared queue.
 * Bay threads (consumers) take the most urgent request and "charge" it.
 * The queue is a PriorityQueue, so an EMERGENCY request is served before a NORMAL one.
 */
public class QueueDemo {
    public static final int EMERGENCY = 1, PREMIUM = 2, NORMAL = 3, STOP = 9;

    /** One charging request. Comparable: lower priority number first, then the one that arrived first. */
    static class Request implements Comparable<Request> {
        final String driver;
        final int priority, minutes;
        final long order;

        Request(String driver, int priority, int minutes, long order) {
            this.driver = driver;
            this.priority = priority;
            this.minutes = minutes;
            this.order = order;
        }

        @Override
        public int compareTo(Request other) {
            if (priority != other.priority) return Integer.compare(priority, other.priority);
            return Long.compare(order, other.order);
        }

        String label() {
            return priority == EMERGENCY ? "EMERGENCY" : priority == PREMIUM ? "PREMIUM" : "NORMAL";
        }
    }

    /**
     * The shared queue = a MONITOR. Only one thread at a time may run a synchronized method (intrinsic lock).
     * "while (condition) wait();" is a GUARDED BLOCK: the thread sleeps until another thread calls notifyAll(),
     * then it checks the condition again (a while loop, not an if, because it may wake up for nothing).
     */
    static class RequestQueue {
        private final PriorityQueue<Request> queue = new PriorityQueue<>();
        private final int capacity;
        private long counter = 0;

        RequestQueue(int capacity) {
            this.capacity = capacity;
        }

        synchronized void put(String driver, int priority, int minutes) throws InterruptedException {
            while (queue.size() >= capacity) {
                wait();                                    // queue is full: wait for a bay to take something
            }
            queue.add(new Request(driver, priority, minutes, counter++));
            notifyAll();                                   // wake the bays: there is something to do
        }

        synchronized Request take() throws InterruptedException {
            while (queue.isEmpty()) {
                wait();                                    // nothing to do: wait for a driver
            }
            Request r = queue.poll();
            notifyAll();                                   // wake the drivers: there is space again
            return r;
        }
    }

    /** A bay is a consumer thread: take a request, "charge" it, repeat until a STOP request arrives. */
    static class Bay extends Thread {
        private final RequestQueue queue;

        Bay(String name, RequestQueue queue) {
            super(name);
            this.queue = queue;
            setDaemon(true);                               // daemon: never keeps the program alive
        }

        @Override
        public void run() {
            try {
                while (true) {
                    Request r = queue.take();
                    if (r.priority == STOP) break;
                    System.out.println("  " + getName() + " is charging " + r.driver + " [" + r.label() + "] for " + r.minutes + " sim-minutes");
                    Thread.sleep(r.minutes * 10L);         // 1 simulated minute = 10 ms
                }
            } catch (InterruptedException e) {
                // asked to stop
            }
        }
    }

    public static void run() throws InterruptedException {
        RequestQueue queue = new RequestQueue(3);          // room for 3 waiting requests: producers will have to wait
        Bay bay1 = new Bay("Bay-1", queue);
        Bay bay2 = new Bay("Bay-2", queue);
        bay1.start();
        bay2.start();
        Thread.sleep(150);
        System.out.println("  Bay threads are idle, state = " + bay1.getState() + "  (wait() inside take())");

        // 3 producer threads, each sends 3 requests; the second driver is an emergency vehicle
        String[] names = {"Aarav", "Simran", "Rohan"};
        int[] priorities = {NORMAL, EMERGENCY, PREMIUM};
        Thread[] drivers = new Thread[names.length];
        for (int i = 0; i < drivers.length; i++) {
            final String name = names[i];
            final int priority = priorities[i];
            drivers[i] = new Thread(() -> {
                try {
                    for (int n = 1; n <= 3; n++) {
                        System.out.println("  " + name + " sends request " + n);
                        queue.put(name + "-" + n, priority, 20 + n * 10);
                    }
                } catch (InterruptedException e) {
                    // stop
                }
            }, "driver-" + name);
            drivers[i].setPriority(priority == EMERGENCY ? Thread.MAX_PRIORITY : Thread.NORM_PRIORITY);   // a hint only
            drivers[i].start();
        }
        for (Thread t : drivers) t.join();                 // wait until every driver has sent everything
        queue.put("STOP", STOP, 0);                        // one STOP per bay (lowest priority = served last)
        queue.put("STOP", STOP, 0);
        bay1.join();
        bay2.join();
        System.out.println("  Both bays finished: " + bay1.getState() + ", " + bay2.getState());
    }
}
