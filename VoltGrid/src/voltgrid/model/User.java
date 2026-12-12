package voltgrid.model;

/**
 * MEMBER 1 - one row of the users table.
 * Private fields + getters = ENCAPSULATION. The wallet changes after top-ups and charging, so it is not final.
 */
public class User {
    private final int id;
    private final String name, email, passwordHash, city;
    private final Role role;
    private double walletBalance;

    public User(int id, String name, String email, String passwordHash, Role role, String city, double walletBalance) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.city = city;
        this.walletBalance = walletBalance;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public Role getRole() { return role; }
    public String getCity() { return city; }
    public double getWalletBalance() { return walletBalance; }
    public void setWalletBalance(double walletBalance) { this.walletBalance = walletBalance; }
    public boolean isAdmin() { return role == Role.ADMIN; }

    @Override
    public String toString() {
        return name + " <" + email + ">";
    }
}
