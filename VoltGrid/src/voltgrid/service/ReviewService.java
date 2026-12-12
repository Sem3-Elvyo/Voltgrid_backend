package voltgrid.service;

import voltgrid.db.LogDao;
import voltgrid.db.ReviewDao;
import voltgrid.db.StationDao;
import voltgrid.exception.VoltGridException;
import voltgrid.model.User;

import java.sql.SQLException;

/** MEMBER 2 - a driver may rate a station only after charging there. */
public class ReviewService {

    public static void add(User user, int stationId, int rating, String comment) throws VoltGridException, SQLException {
        if (rating < 1 || rating > 5) throw new VoltGridException("Rating must be from 1 to 5 stars.");
        comment = comment == null ? "" : comment.trim();
        if (comment.isEmpty()) comment = "(no comment)";
        if (comment.length() > 200) throw new VoltGridException("Comment can have at most 200 characters.");
        if (StationDao.getById(stationId) == null) throw new VoltGridException("Station " + stationId + " does not exist.");
        if (!ReviewDao.hasCharged(user.getId(), stationId)) {
            throw new VoltGridException("You can only review a station where you have charged.");
        }
        ReviewDao.save(user.getId(), stationId, rating, comment);
        LogDao.add(user.getId(), "REVIEW", "Rated station #" + stationId + " with " + rating + " stars");
    }
}
