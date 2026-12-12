package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.UserDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.Role;
import voltgrid.model.User;
import voltgrid.util.TextUtil;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;

/** MEMBER 2 - register and login. Passwords are never stored as plain text: we store a SHA-256 hash. */
public class AuthService {

    /** "demo123" -> 64 hex characters. The same password always gives the same hash, but it cannot be turned back. */
    public static String hash(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(password.getBytes());
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));             // each byte becomes 2 hex characters
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing in this Java", e);   // cannot happen on a normal JDK
        }
    }

    public static User register(String name, String email, String password, String city) throws VoltGridException, SQLException {
        if (name == null || name.trim().length() < 2) throw new VoltGridException("Name must have at least 2 letters.");
        if (!TextUtil.isValidEmail(email)) throw new VoltGridException("That does not look like an email address.");
        if (!TextUtil.isStrongPassword(password)) throw new VoltGridException("Password needs at least 6 characters, with a letter and a digit.");
        if (city == null || city.trim().isEmpty()) throw new VoltGridException("City is required.");
        email = email.trim().toLowerCase();
        if (UserDao.findByEmail(email) != null) throw new VoltGridException("This email is already registered.");

        int id = UserDao.create(TextUtil.titleCase(name), email, hash(password), Role.DRIVER, TextUtil.titleCase(city));
        LogDao.add(id, "REGISTER", "New driver account " + email);
        return UserDao.findById(id);
    }

    /** Same message for "no such email" and "wrong password", so nobody can find out which emails exist. */
    public static User login(String email, String password) throws VoltGridException, SQLException {
        User u = (email == null) ? null : UserDao.findByEmail(email.trim().toLowerCase());
        if (u == null || password == null || !u.getPasswordHash().equals(hash(password))) {
            throw new VoltGridException("Wrong email or password.");
        }
        LogDao.add(u.getId(), "LOGIN", u.getName() + " logged in");
        return u;
    }
}
