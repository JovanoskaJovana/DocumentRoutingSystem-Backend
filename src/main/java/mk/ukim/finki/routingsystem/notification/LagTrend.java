package mk.ukim.finki.routingsystem.notification;

/**
 * Tells a rush that is being worked off apart from a consumer that can't keep up.
 * A big lag that shrinks is fine; a small lag that keeps growing is not.
 */
class LagTrend {

  static final int GROWING_AFTER = 3;

  private Long previous;
  private int increases;

  /**
   * @return true when the lag has grown in at least {@link #GROWING_AFTER} checks in a row
   */
  boolean isGrowing(long lag) {
    increases = previous != null && lag > previous ? increases + 1 : 0;
    previous = lag;
    return increases >= GROWING_AFTER;
  }
}
