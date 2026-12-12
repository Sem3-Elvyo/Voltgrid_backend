package voltgrid.web;

import voltgrid.model.Booking;
import voltgrid.model.LogEntry;
import voltgrid.model.Payment;
import voltgrid.model.Review;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.model.User;
import voltgrid.model.Vehicle;
import voltgrid.model.WalletTxn;
import voltgrid.model.Charger;
import voltgrid.service.ChargingSession;
import voltgrid.util.Json;
import voltgrid.util.Pair;

import java.util.List;
import java.util.Map;

/**
 * MEMBER 4 - turns our model objects into JSON text for the browser (uses the small Json helper).
 * Dates are sent as "yyyy-MM-ddTHH:mm" text.
 */
public class JsonView {

    private static String time(java.time.LocalDateTime t) {
        return t.toString().substring(0, 16);
    }

    public static String user(User u) {
        return Json.obj().put("id", u.getId()).put("name", u.getName()).put("email", u.getEmail())
                .put("city", u.getCity()).put("role", u.getRole().name()).put("wallet", u.getWalletBalance()).toString();
    }

    public static String vehicle(Vehicle v) {
        return Json.obj().put("id", v.getId()).put("model", v.getModel()).put("plate", v.getPlate())
                .put("batteryKwh", v.getBatteryKwh()).put("maxKw", v.getMaxKw()).put("soc", v.getSoc()).toString();
    }

    public static String station(Station s) {
        return Json.obj().put("id", s.getId()).put("name", s.getName()).put("city", s.getCity()).put("type", s.getType())
                .put("plug", Charger.of(s).connector()).put("ports", s.getPorts()).put("free", s.getFreePorts())
                .put("charging", s.getChargingNow()).put("booked", s.getBookedNow())
                .put("powerKw", s.getPowerKw()).put("price", s.getPricePerKwh()).put("distanceKm", s.getDistanceKm())
                .put("available", s.isAvailable()).put("rating", s.getAvgRating()).put("reviews", s.getReviewCount()).toString();
    }

    public static String booking(Booking b) {
        return Json.obj().put("id", b.getId()).put("userName", b.getUserName()).put("stationId", b.getStationId())
                .put("station", b.getStationName()).put("start", time(b.getStart())).put("end", time(b.getEnd()))
                .put("status", b.getStatus()).toString();
    }

    public static String session(SessionRecord r) {
        return Json.obj().put("id", r.getId()).put("date", time(r.getDate())).put("user", r.getUserName())
                .put("car", r.getVehicleModel()).put("station", r.getStationName()).put("startSoc", r.getStartSoc())
                .put("endSoc", r.getEndSoc()).put("kwh", r.getEnergyKwh()).put("cost", r.getCost())
                .put("status", r.getStatus()).toString();
    }

    public static String txn(WalletTxn t) {
        return Json.obj().put("id", t.getId()).put("time", time(t.getTime())).put("type", t.getType())
                .put("amount", t.getAmount()).put("balance", t.getBalanceAfter()).put("note", t.getNote()).toString();
    }

    public static String payment(Payment p) {
        return Json.obj().put("id", p.getId()).put("reference", p.getReference()).put("time", time(p.getTime()))
                .put("user", p.getUserName()).put("sessionId", p.getSessionId()).put("kind", p.getKind())
                .put("method", p.getMethod()).put("detail", p.getDetail()).put("amount", p.getAmount())
                .put("discount", p.getDiscount()).put("promo", p.getPromo()).put("status", p.getStatus()).toString();
    }

    public static String review(Review r) {
        return Json.obj().put("user", r.getUserName()).put("rating", r.getRating()).put("comment", r.getComment())
                .put("time", time(r.getTime())).toString();
    }

    public static String log(LogEntry e) {
        return Json.obj().put("time", time(e.getTime())).put("user", e.getUserName()).put("action", e.getAction())
                .put("details", e.getDetails()).toString();
    }

    /** A (label, number) pair, used by the bar charts. */
    public static String pair(Pair<String, Double> p) {
        return Json.obj().put("label", p.getFirst()).put("value", p.getSecond()).toString();
    }

    public static String charging(ChargingSession s) {
        return Json.obj().put("running", true).put("soc", s.getSoc()).put("target", s.getTargetSoc())
                .put("kwh", s.getEnergyKwh()).put("cost", s.getCost()).put("price", s.getPricePerKwh())
                .put("station", s.getStation().getName()).put("stationId", s.getStation().getId())
                .put("car", s.getVehicle().toString()).put("state", s.getThreadState().name()).toString();
    }

    public static String numbers(int[] values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(values[i]);
        }
        return sb.append(']').toString();
    }

    public static String counts(Map<String, Long> map) {
        Json.Obj o = Json.obj();
        for (Map.Entry<String, Long> e : map.entrySet()) o.put(e.getKey(), e.getValue().intValue());
        return o.toString();
    }

    public static <T> String list(List<T> items, java.util.function.Function<T, String> f) {
        return Json.list(items, f);
    }
}
