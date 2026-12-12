package voltgrid.model;

import java.time.LocalDateTime;

/** MEMBER 1 - one row of the bookings table (joined with the user and station names). */
public class Booking {
    private final int id, userId, stationId;
    private final String userName, stationName, status;
    private final LocalDateTime start, end;

    public Booking(int id, int userId, String userName, int stationId, String stationName,
                   LocalDateTime start, LocalDateTime end, String status) {
        this.id = id;
        this.userId = userId;
        this.userName = userName;
        this.stationId = stationId;
        this.stationName = stationName;
        this.start = start;
        this.end = end;
        this.status = status;
    }

    public int getId() { return id; }
    public int getUserId() { return userId; }
    public String getUserName() { return userName; }
    public int getStationId() { return stationId; }
    public String getStationName() { return stationName; }
    public LocalDateTime getStart() { return start; }
    public LocalDateTime getEnd() { return end; }
    public String getStatus() { return status; }
}
