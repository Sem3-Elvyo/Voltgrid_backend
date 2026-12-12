package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.StationDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Station;
import voltgrid.util.TextUtil;

import java.sql.SQLException;
import java.util.List;

/**
 * MEMBER 2 - station rules (validation) on top of StationDao. Both the menu, the CSV import and the web layer use it,
 * so the rules are written only once.
 */
public class StationService {

    /** All stations from the database, plus how many cars are charging at each one right now (from the threads). */
    public static List<Station> list() throws SQLException {
        List<Station> stations = StationDao.listAll();
        for (Station s : stations) {
            s.setChargingNow(ChargingSession.countAt(s.getId()));
        }
        return stations;
    }

    public static Station get(int id) throws SQLException {
        for (Station s : list()) {
            if (s.getId() == id) return s;
        }
        return null;
    }

    /** Checks every field and returns a Station object (id 0 = not saved yet). Throws a clear message if something is wrong. */
    public static Station validate(String name, String city, String type, int ports, double powerKw, double price, double distanceKm)
            throws VoltGridException {
        if (name == null || name.trim().length() < 3) throw new VoltGridException("Station name needs at least 3 characters.");
        if (city == null || city.trim().isEmpty()) throw new VoltGridException("City is required.");
        if (type == null || !(type.equalsIgnoreCase("AC") || type.equalsIgnoreCase("DC"))) throw new VoltGridException("Type must be AC or DC.");
        if (ports < 1 || ports > 20) throw new VoltGridException("Ports must be from 1 to 20.");
        if (powerKw < 1 || powerKw > 400) throw new VoltGridException("Power must be from 1 to 400 kW.");
        if (price < 1 || price > 200) throw new VoltGridException("Price per kWh must be from 1 to 200.");
        if (distanceKm < 0 || distanceKm > 500) throw new VoltGridException("Distance must be from 0 to 500 km.");
        return new Station(0, TextUtil.titleCase(name), TextUtil.titleCase(city), type.toUpperCase(), ports, powerKw, price, distanceKm, true);
    }

    public static int add(int adminId, String name, String city, String type, int ports, double powerKw, double price, double distanceKm)
            throws VoltGridException, SQLException {
        Station s = validate(name, city, type, ports, powerKw, price, distanceKm);
        if (StationDao.nameExists(s.getName())) throw new VoltGridException("A station with this name already exists.");
        int id = StationDao.add(s.getName(), s.getCity(), s.getType(), s.getPorts(), s.getPowerKw(), s.getPricePerKwh(), s.getDistanceKm());
        LogDao.add(adminId, "STATION_ADD", "Added station #" + id + " " + s.getName());
        return id;
    }

    public static void update(int adminId, int stationId, double price, boolean available) throws VoltGridException, SQLException {
        if (price < 1 || price > 200) throw new VoltGridException("Price per kWh must be from 1 to 200.");
        if (!StationDao.update(stationId, price, available)) throw new VoltGridException("Station " + stationId + " does not exist.");
        LogDao.add(adminId, "STATION_UPDATE", "Station #" + stationId + " price " + price + ", available " + available);
    }

    public static void delete(int adminId, int stationId) throws VoltGridException, SQLException {
        if (ChargingSession.countAt(stationId) > 0) throw new VoltGridException("Cars are charging there right now. Try again later.");
        if (!StationDao.delete(stationId)) throw new VoltGridException("Station " + stationId + " does not exist.");
        LogDao.add(adminId, "STATION_DELETE", "Deleted station #" + stationId);
    }
}
