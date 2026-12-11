#!/usr/bin/env bash
# 创建四个站点的独立 PostgreSQL 数据库（需 PostgreSQL 已启动）
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DRIVER="$HOME/.m2/repository/org/postgresql/postgresql/42.7.4/postgresql-42.7.4.jar"

if [ ! -f "$DRIVER" ]; then
  echo "未找到 PostgreSQL JDBC 驱动：$DRIVER"
  exit 1
fi

cat > "$ROOT/.tools/CreateDBs.java" <<'EOF'
import java.sql.*;
public class CreateDBs {
  public static void main(String[] a) throws Exception {
    Class.forName("org.postgresql.Driver");
    Connection c = DriverManager.getConnection("jdbc:postgresql://localhost:5432/postgres", "postgres", "postgres");
    Statement s = c.createStatement();
    for (String db : new String[]{"ecommerce","adplatform","newsmedia","feedmedia"}) {
      try { s.executeUpdate("CREATE DATABASE " + db); System.out.println(db + ": 已创建"); }
      catch (SQLException e) {
        if (e.getMessage().contains("already exists")) System.out.println(db + ": 已存在");
        else throw e;
      }
    }
    c.close();
  }
}
EOF

mkdir -p "$ROOT/.tools"
cd "$ROOT/.tools"
javac -cp "$DRIVER" CreateDBs.java
java -cp "$DRIVER:." CreateDBs
