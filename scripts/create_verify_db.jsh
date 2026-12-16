// Creates the scratch verification database used only by the safe boot check.
import java.sql.*;

String url = "jdbc:postgresql://localhost:5433/postgres";
try (Connection c = DriverManager.getConnection(url, "circularchain", "circularchain");
     Statement s = c.createStatement()) {
    ResultSet rs = s.executeQuery("select 1 from pg_database where datname = 'circularchain_verify'");
    if (rs.next()) {
        System.out.println("EXISTS");
    } else {
        s.execute("create database circularchain_verify");
        System.out.println("CREATED");
    }
}
/exit
