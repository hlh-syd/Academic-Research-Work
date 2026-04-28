package com.researchos.support;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Db {
  private Db() {}

  public static Map<String, Object> row(ResultSet rs) throws SQLException {
    ResultSetMetaData meta = rs.getMetaData();
    Map<String, Object> out = new LinkedHashMap<>();
    for (int i = 1; i <= meta.getColumnCount(); i++) {
      Object value = rs.getObject(i);
      if (value instanceof LocalDate || value instanceof LocalDateTime) {
        value = value.toString();
      }
      out.put(toCamel(meta.getColumnLabel(i)), value);
    }
    return out;
  }

  private static String toCamel(String value) {
    StringBuilder out = new StringBuilder();
    boolean upper = false;
    for (char ch : value.toCharArray()) {
      if (ch == '_') {
        upper = true;
      } else if (upper) {
        out.append(Character.toUpperCase(ch));
        upper = false;
      } else {
        out.append(ch);
      }
    }
    return out.toString();
  }
}
