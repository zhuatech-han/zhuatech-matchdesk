package cn.zhuatech.matchdesk;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class RulesTest {
  @Test
  void brackets() {
    for (int i = 2; i <= 1024; i++) {
      int n = Book.bracket(i);
      assertTrue(n >= i && n / 2 < i && Integer.bitCount(n) == 1);
      assertTrue(n - i < n / 2);
    }
  }

  @Test
  void fields() {
    assertEquals("学校；等级:A/B", Book.fields("学校；等级:A/B"));
    assertThrows(Problem.class, () -> Book.fields("甲；乙；丙；丁；戊；己"));
  }

  @Test
  void duplicate() {
    assertThrows(Problem.class, () -> Book.fields("学校；学校"));
  }

  @Test
  void options() {
    assertThrows(Problem.class, () -> Book.fields("类别:A/"));
  }

  @Test
  void time() {
    assertThrows(
        java.time.DateTimeException.class, () -> Book.date(Map.of("a", "2027-02-29T08:30"), "a"));
  }

  @Test
  void amount() {
    assertThrows(Problem.class, () -> Book.number(Map.of("a", "1.01"), "a", 0, 100));
  }

  @Test
  void version() {
    assertThrows(Problem.class, () -> Book.version(Map.of("rev", 2), Map.of("rev", "1")));
  }

  @Test
  void passwords() {
    assertThrows(Problem.class, () -> Rules.password("short"));
  }
}
