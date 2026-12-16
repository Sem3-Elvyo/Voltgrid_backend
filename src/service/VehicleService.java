package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.VehicleDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.User;
import voltgrid.util.TextUtil;

import java.sql.SQLException;

/** MEMBER 2 - rules for adding and removing a driver's cars. */
public class VehicleService {
    public static final int MAX_CARS = 5;

    public static int add(User user, String model, String plate, double batteryKwh, double maxKw, double soc)
            throws VoltGridException, SQLException {
        if (model == null || model.trim().length() < 2) throw new VoltGridException("Car model is required.");
        plate = plate == null ? "" : plate.trim().toUpperCase().replace(" ", "");
        if (!TextUtil.isValidPlate(plate)) throw new VoltGridException("Number plate must look like PB11CA1001.");
        if (batteryKwh < 5 || batteryKwh > 200) throw new VoltGridException("Battery size must be from 5 to 200 kWh.");
        if (maxKw < 1 || maxKw > 350) throw new VoltGridException("Max charging power must be from 1 to 350 kW.");
        if (soc < 0 || soc > 100) throw new VoltGridException("Battery % must be from 0 to 100.");
        if (VehicleDao.listByUser(user.getId()).size() >= MAX_CARS) throw new VoltGridException("You can add up to " + MAX_CARS + " cars.");
        if (VehicleDao.plateExists(plate)) throw new VoltGridException("A car with this number plate already exists.");

        int id = VehicleDao.add(user.getId(), TextUtil.titleCase(model), plate, batteryKwh, maxKw, soc);
        LogDao.add(user.getId(), "VEHICLE_ADD", "Added " + model + " " + plate);
        return id;
    }

    public static void remove(User user, int vehicleId) throws VoltGridException, SQLException {
        ChargingSession running = ChargingSession.getFor(user.getId());
        if (running != null && running.getVehicle().getId() == vehicleId) {
            throw new VoltGridException("This car is charging right now. Stop the session first.");
        }
        if (!VehicleDao.delete(user.getId(), vehicleId)) throw new VoltGridException("That car is not in your list.");
        LogDao.add(user.getId(), "VEHICLE_REMOVE", "Removed car #" + vehicleId);
    }
}
