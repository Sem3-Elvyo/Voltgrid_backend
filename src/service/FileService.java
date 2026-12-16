package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.PaymentDao;
import voltgrid.db.SessionDao;
import voltgrid.db.StationDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.LogEntry;
import voltgrid.model.Payment;
import voltgrid.model.SessionRecord;
import voltgrid.model.Station;
import voltgrid.util.CsvUtil;
import voltgrid.util.Input;
import voltgrid.util.TextUtil;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StreamTokenizer;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * MEMBER 3 - FILE HANDLING.
 *   character streams : FileWriter / FileReader (text, CSV)          -> exports, import, receipts
 *   byte streams      : FileInputStream / FileOutputStream (any file) -> backup copy
 *   StreamTokenizer   : splits a text file into numbers and words      -> bulk price update
 * try-with-resources closes every stream, even when an exception happens.
 */
public class FileService {
    public static final String EXPORT_DIR = "exports", RECEIPT_DIR = "receipts", BACKUP_DIR = "backups";

    /** Result of an import: how many rows were accepted, plus one message for every bad row. */
    public static class ImportResult {
        public int accepted = 0;
        public final List<String> errors = new ArrayList<>();
    }

    private static void makeFolder(String dir) throws IOException {
        File folder = new File(dir);
        if (!folder.exists() && !folder.mkdirs()) throw new IOException("Cannot create folder " + dir);
    }

    // ---------------------------------------------------------------- export (FileWriter)

    /** Writes the sessions to a CSV file. Returns the number of rows written. */
    public static int exportHistoryCsv(List<SessionRecord> list, String path) throws IOException {
        makeFolder(parentOf(path));
        try (BufferedWriter out = new BufferedWriter(new FileWriter(path))) {           // BufferedWriter makes writing faster
            out.write("id,date,driver,car,station,start_percent,end_percent,energy_kwh,cost_rs,status");
            out.newLine();
            for (SessionRecord r : list) {
                out.write(CsvUtil.line(r.getId(), r.getDate().format(Input.FORMAT), CsvUtil.text(r.getUserName()), CsvUtil.text(r.getVehicleModel()),
                        CsvUtil.text(r.getStationName()), r.getStartSoc(), r.getEndSoc(), r.getEnergyKwh(), r.getCost(), r.getStatus()));
                out.newLine();
            }
        }
        return list.size();
    }

    public static int exportStationsCsv(List<Station> list, String path) throws IOException {
        makeFolder(parentOf(path));
        try (BufferedWriter out = new BufferedWriter(new FileWriter(path))) {
            out.write("name,city,type,ports,power_kw,price_per_kwh,distance_km");       // same columns the import reads
            out.newLine();
            for (Station s : list) {
                out.write(CsvUtil.line(CsvUtil.text(s.getName()), CsvUtil.text(s.getCity()), s.getType(), s.getPorts(), s.getPowerKw(), s.getPricePerKwh(), s.getDistanceKm()));
                out.newLine();
            }
        }
        return list.size();
    }

    public static int exportLog(List<LogEntry> list, String path) throws IOException {
        makeFolder(parentOf(path));
        try (BufferedWriter out = new BufferedWriter(new FileWriter(path))) {
            for (LogEntry e : list) {
                out.write(e.getTime().format(Input.FORMAT) + " | " + e.getUserName() + " | " + e.getAction() + " | " + e.getDetails());
                out.newLine();
            }
        }
        return list.size();
    }

    // ---------------------------------------------------------------- payment receipt as CSV

    /**
     * The CSV RECEIPT of one payment: two columns (Field, Value), so it opens in Excel like a receipt.
     * Saved as receipts/payment_<reference>.csv. 'session' may be null (a wallet top-up has no session).
     * Returns the path.
     */
    public static String writePaymentReceiptCsv(Payment p, SessionRecord session) throws IOException {
        makeFolder(RECEIPT_DIR);
        String path = RECEIPT_DIR + "/payment_" + p.getReference() + ".csv";
        try (BufferedWriter out = new BufferedWriter(new FileWriter(path))) {
            String[][] rows = {
                {"Field", "Value"},
                {"Receipt number", p.getReference()},
                {"Date", p.getTime().format(Input.FORMAT)},
                {"Customer", CsvUtil.text(p.getUserName())},
                {"Payment type", p.getKind()},
                {"Method", p.getMethod()},
                {"Paid with", CsvUtil.text(p.getDetail())},
                {"Station", session == null ? "-" : CsvUtil.text(session.getStationName())},
                {"Car", session == null ? "-" : CsvUtil.text(session.getVehicleModel())},
                {"Energy (kWh)", session == null ? "-" : String.format("%.2f", session.getEnergyKwh())},
                {"Price before discount (Rs)", String.format("%.2f", p.getAmount() + p.getDiscount())},
                {"Discount (Rs)", String.format("%.2f", p.getDiscount())},
                {"Promo / tier", p.getPromo().isEmpty() ? "-" : p.getPromo()},
                {"Amount (Rs)", String.format("%.2f", p.getAmount())},
                {"Status", p.getStatus()}
            };
            for (String[] row : rows) {
                out.write(CsvUtil.line((Object[]) row));
                out.newLine();
            }
        }
        return path;
    }

    /** All payments as a normal CSV table (one row per payment). Returns the number of rows. */
    public static int exportPaymentsCsv(List<Payment> list, String path) throws IOException {
        makeFolder(parentOf(path));
        try (BufferedWriter out = new BufferedWriter(new FileWriter(path))) {
            out.write("reference,date,customer,type,method,paid_with,session_id,amount_rs,discount_rs,promo,status");
            out.newLine();
            for (Payment p : list) {
                out.write(CsvUtil.line(p.getReference(), p.getTime().format(Input.FORMAT), CsvUtil.text(p.getUserName()), p.getKind(),
                        p.getMethod(), CsvUtil.text(p.getDetail()), p.getSessionId() == 0 ? "" : p.getSessionId(),
                        p.getAmount(), p.getDiscount(), p.getPromo(), p.getStatus()));
                out.newLine();
            }
        }
        return list.size();
    }

    // ---------------------------------------------------------------- receipt (StringBuilder + FileWriter)

    /** Builds a text receipt with a StringBuilder and saves it as receipts/receipt_<id>.txt. Returns the path. */
    public static String writeReceipt(SessionRecord r) throws IOException {
        makeFolder(RECEIPT_DIR);
        String line = "----------------------------------------\n";
        StringBuilder sb = new StringBuilder();
        sb.append(line).append("           VOLTGRID RECEIPT #").append(r.getId()).append('\n').append(line);
        sb.append(String.format("Driver   : %s%n", r.getUserName()));
        sb.append(String.format("Car      : %s%n", r.getVehicleModel()));
        sb.append(String.format("Station  : %s%n", r.getStationName()));
        sb.append(String.format("Date     : %s%n", r.getDate().format(Input.FORMAT)));
        sb.append(String.format("Battery  : %.1f%% -> %.1f%%%n", r.getStartSoc(), r.getEndSoc()));
        sb.append(String.format("Energy   : %.2f kWh%n", r.getEnergyKwh()));
        sb.append(String.format("Amount   : %s%n", TextUtil.money(r.getCost())));
        sb.append(String.format("Status   : %s%n", r.getStatus())).append(line);
        String path = RECEIPT_DIR + "/receipt_" + r.getId() + ".txt";
        try (FileWriter out = new FileWriter(path)) {
            out.write(sb.toString());
        }
        return path;
    }

    /** Reads a whole text file with a BufferedReader (FileReader) and returns it as one String. */
    public static String readText(String path) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader in = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = in.readLine()) != null) {            // readLine() gives null at the end of the file
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- import (FileReader + validation + collections)

    /**
     * Reads stations from a CSV file. Every line is checked; a bad line is reported ("line 4: ...") and skipped,
     * the good lines are saved in one batch. Duplicate names (in the file or the database) are rejected.
     */
    public static ImportResult importStationsCsv(String path) throws IOException, SQLException {
        ImportResult result = new ImportResult();
        Set<String> names = new HashSet<>();                    // a Set: fast "have we seen this name?" check
        for (Station s : StationDao.listAll()) names.add(s.getName().toLowerCase());
        List<Station> good = new ArrayList<>();

        try (BufferedReader in = new BufferedReader(new FileReader(path))) {
            String line = in.readLine();                        // first line = header, skip it
            int number = 1;
            while ((line = in.readLine()) != null) {
                number++;
                if (line.trim().isEmpty()) continue;
                try {
                    List<String> p = CsvUtil.split(line);
                    if (p.size() != 7) throw new VoltGridException("expected 7 columns but found " + p.size());
                    Station s = StationService.validate(p.get(0), p.get(1), p.get(2), Integer.parseInt(p.get(3)),
                            Double.parseDouble(p.get(4)), Double.parseDouble(p.get(5)), Double.parseDouble(p.get(6)));
                    if (!names.add(s.getName().toLowerCase())) throw new VoltGridException("station '" + s.getName() + "' already exists");
                    good.add(s);
                } catch (NumberFormatException e) {             // Integer.parseInt / Double.parseDouble failed
                    result.errors.add("line " + number + ": a number column is not a number");
                } catch (VoltGridException e) {
                    result.errors.add("line " + number + ": " + e.getMessage());
                }
            }
        }
        if (!good.isEmpty()) StationDao.addAll(good);
        result.accepted = good.size();
        return result;
    }

    // ---------------------------------------------------------------- StreamTokenizer

    /**
     * Reads a file of "stationId newPrice" pairs, for example:
     *      # id  price
     *      1  19.5
     *      3  12.0
     * StreamTokenizer splits the text into number and word tokens and skips the # comments.
     */
    public static ImportResult applyPriceFile(String path) throws IOException, SQLException {
        ImportResult result = new ImportResult();
        try (BufferedReader in = new BufferedReader(new FileReader(path))) {
            StreamTokenizer tokens = new StreamTokenizer(in);
            tokens.commentChar('#');                            // everything after # on a line is ignored
            while (tokens.nextToken() != StreamTokenizer.TT_EOF) {
                if (tokens.ttype != StreamTokenizer.TT_NUMBER) {
                    result.errors.add("unexpected text '" + tokens.sval + "' (expected a station id)");
                    continue;
                }
                int id = (int) tokens.nval;                     // nval = the number we just read
                if (tokens.nextToken() != StreamTokenizer.TT_NUMBER) {
                    result.errors.add("station " + id + ": the price is missing");
                    break;
                }
                double price = tokens.nval;
                if (price < 1 || price > 200) {
                    result.errors.add("station " + id + ": price " + price + " is not between 1 and 200");
                } else if (StationDao.updatePrice(id, price)) {
                    result.accepted++;
                } else {
                    result.errors.add("station " + id + " does not exist");
                }
            }
        }
        return result;
    }

    // ---------------------------------------------------------------- byte streams: backup

    /** Copies ANY file byte by byte with FileInputStream / FileOutputStream. Returns the number of bytes copied. */
    public static long copyFile(String from, String to) throws IOException {
        makeFolder(parentOf(to));
        long total = 0;
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(to)) {
            byte[] buffer = new byte[4096];                     // copy 4 KB at a time
            int read;
            while ((read = in.read(buffer)) != -1) {            // read() returns -1 at the end of the file
                out.write(buffer, 0, read);
                total += read;
            }
        }
        return total;
    }

    /** Backup: export stations, history and log to CSV/text, then copy each file into backups/<timestamp>/. Returns that folder. */
    public static String backupAll() throws IOException, SQLException {
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String[] names = {"stations.csv", "sessions.csv", "activity_log.txt", "payments.csv"};
        exportStationsCsv(StationDao.listAll(), EXPORT_DIR + "/" + names[0]);
        exportHistoryCsv(SessionDao.listAll(), EXPORT_DIR + "/" + names[1]);
        exportPaymentsCsv(PaymentDao.all(), EXPORT_DIR + "/payments.csv");
        exportLog(LogDao.recent(1000), EXPORT_DIR + "/" + names[2]);
        String folder = BACKUP_DIR + "/" + stamp;
        for (String name : names) {
            copyFile(EXPORT_DIR + "/" + name, folder + "/" + name);
        }
        return folder;
    }

    private static String parentOf(String path) {
        String parent = new File(path).getParent();
        return parent == null ? "." : parent;
    }
}
