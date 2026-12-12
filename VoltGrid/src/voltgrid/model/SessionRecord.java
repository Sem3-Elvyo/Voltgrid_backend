package voltgrid.model;

import java.time.LocalDateTime;

/** MEMBER 1 - one finished charging session (a row of charging_sessions, joined with names). */
public class SessionRecord {
    private final int id, userId, stationId;           // stationId is 0 when the station was deleted
    private final String userName, vehicleModel, stationName, status;
    private final LocalDateTime date;
    private final double startSoc, endSoc, energyKwh, cost;

    public SessionRecord(int id, int userId, String userName, String vehicleModel, int stationId, String stationName,
                         LocalDateTime date, double startSoc, double endSoc, double energyKwh, double cost, String status) {
        this.id = id;
        this.userId = userId;
        this.userName = userName;
        this.vehicleModel = vehicleModel;
        this.stationId = stationId;
        this.stationName = stationName;
        this.date = date;
        this.startSoc = startSoc;
        this.endSoc = endSoc;
        this.energyKwh = energyKwh;
        this.cost = cost;
        this.status = status;
    }

    public int getId() { return id; }
    public int getUserId() { return userId; }
    public String getUserName() { return userName; }
    public String getVehicleModel() { return vehicleModel; }
    public int getStationId() { return stationId; }
    public String getStationName() { return stationName; }
    public LocalDateTime getDate() { return date; }
    public double getStartSoc() { return startSoc; }
    public double getEndSoc() { return endSoc; }
    public double getEnergyKwh() { return energyKwh; }
    public double getCost() { return cost; }
    public String getStatus() { return status; }
}
