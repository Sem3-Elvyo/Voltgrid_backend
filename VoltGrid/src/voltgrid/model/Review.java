package voltgrid.model;

import java.time.LocalDateTime;

/** MEMBER 1 - one star rating (1 to 5) with a short comment, written by a driver for a station. */
public class Review {
    private final int id, stationId, rating;
    private final String userName, stationName, comment;
    private final LocalDateTime time;

    public Review(int id, int stationId, String stationName, String userName, int rating, String comment, LocalDateTime time) {
        this.id = id;
        this.stationId = stationId;
        this.stationName = stationName;
        this.userName = userName;
        this.rating = rating;
        this.comment = comment;
        this.time = time;
    }

    public int getId() { return id; }
    public int getStationId() { return stationId; }
    public String getStationName() { return stationName; }
    public String getUserName() { return userName; }
    public int getRating() { return rating; }
    public String getComment() { return comment; }
    public LocalDateTime getTime() { return time; }
}
