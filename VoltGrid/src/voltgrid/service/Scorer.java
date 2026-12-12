package voltgrid.service;

import voltgrid.model.Station;
import voltgrid.model.Vehicle;

/**
 * MEMBER 4 - FUNCTIONAL INTERFACE: exactly one abstract method, so a LAMBDA can be used instead of a class.
 * A Scorer gives a station a number from 0 (bad) to 1 (perfect) for one car.
 */
@FunctionalInterface
public interface Scorer {
    double score(Station station, Vehicle car);
}
