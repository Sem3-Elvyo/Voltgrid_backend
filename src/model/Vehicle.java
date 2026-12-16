package voltgrid.model;

/** MEMBER 1 - one row of the vehicles table. A user can own many cars. "soc" = state of charge = battery %. */
public class Vehicle {
    private final int id, userId;
    private final String model, plate;
    private final double batteryKwh, maxKw;
    private double soc;                                // changes after charging

    public Vehicle(int id, int userId, String model, String plate, double batteryKwh, double maxKw, double soc) {
        this.id = id;
        this.userId = userId;
        this.model = model;
        this.plate = plate;
        this.batteryKwh = batteryKwh;
        this.maxKw = maxKw;
        this.soc = soc;
    }

    public int getId() { return id; }
    public int getUserId() { return userId; }
    public String getModel() { return model; }
    public String getPlate() { return plate; }
    public double getBatteryKwh() { return batteryKwh; }
    public double getMaxKw() { return maxKw; }
    public double getSoc() { return soc; }
    public void setSoc(double soc) { this.soc = soc; }

    @Override
    public String toString() {
        return model + " (" + plate + ")";
    }
}
