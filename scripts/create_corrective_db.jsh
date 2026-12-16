// Creates the scratch database used by the corrective verification run.
// It is separate from the developer database and from circularchain_test.
import java.sql.*;

String url = "jdbc:postgresql://localhost:5433/postgres";
try (Connection c = DriverManager.getConnection(url, "circularchain", "circularchain");
     Statement s = c.createStatement()) {
    ResultSet rs = s.executeQuery("select 1 from pg_database where datname = 'circularchain_corrective'");
    if (rs.next()) {
        System.out.println("EXISTS");
    } else {
        s.execute("create database circularchain_corrective");
        System.out.println("CREATED");
    }
}
/exit
