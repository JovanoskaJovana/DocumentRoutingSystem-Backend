package mk.ukim.finki.routingsystem.notification;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two teams from Session 17: a big lag that shrinks and a small lag that keeps growing.
 */
class LagTrendTest {

  private final LagTrend trend = new LagTrend();

  @Test
  void aBigLagThatShrinksIsNotAProblem() {
    assertThat(trend.isGrowing(5000)).isFalse();
    assertThat(trend.isGrowing(3000)).isFalse();
    assertThat(trend.isGrowing(1000)).isFalse();
    assertThat(trend.isGrowing(0)).isFalse();
  }

  @Test
  void aSmallLagThatKeepsGrowingIsAProblem() {
    assertThat(trend.isGrowing(50)).isFalse();
    assertThat(trend.isGrowing(100)).isFalse();
    assertThat(trend.isGrowing(150)).isFalse();
    assertThat(trend.isGrowing(200)).isTrue();
  }

  @Test
  void aPauseStartsTheCountAgain() {
    trend.isGrowing(1);
    trend.isGrowing(2);
    trend.isGrowing(3);
    trend.isGrowing(3);

    assertThat(trend.isGrowing(4)).isFalse();
  }
}
