package voltgrid.model;

import java.time.LocalDateTime;

/** MEMBER 1 - one line of the activity log (who did what, when). */
public class LogEntry {
    private final int id;
    private final String userName, action, details;
    private final LocalDateTime time;

    public LogEntry(int id, String userName, String action, String details, LocalDateTime time) {
        this.id = id;
        this.userName = userName;
        this.action = action;
        this.details = details;
        this.time = time;
    }

    public int getId() { return id; }
    public String getUserName() { return userName; }
    public String getAction() { return action; }
    public String getDetails() { return details; }
    public LocalDateTime getTime() { return time; }
}
