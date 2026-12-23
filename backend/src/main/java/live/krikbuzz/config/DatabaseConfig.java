package live.krikbuzz.config;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Accepts the postgresql://user:pass@host/db string that Supabase shows, which JDBC cannot read directly. */
@Configuration
class DatabaseConfig {

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(AppProperties props) {
        if (props.databaseUrl() == null || props.databaseUrl().isBlank()) {
            throw new IllegalStateException("DATABASE_URL is not set. For a local run use: mvn spring-boot:test-run");
        }
        var login = Login.parse(props.databaseUrl());
        var source = new HikariDataSource();
        source.setJdbcUrl(login.jdbcUrl());
        source.setUsername(login.user());
        source.setPassword(login.password());
        // Our tables live outside "public", so Supabase's auto-generated REST API never exposes them.
        source.setConnectionInitSql("set search_path to krikbuzz");
        return source;
    }

    record Login(String jdbcUrl, String user, String password) {
        /** Splits at the last "@", so a password that contains one works without being percent-encoded. */
        static Login parse(String url) {
            String rest = url.strip().replaceFirst("^postgres(ql)?://", "");
            int at = rest.lastIndexOf('@');
            if (at < 0) throw new IllegalStateException("DATABASE_URL must look like postgresql://user:password@host:5432/postgres");
            // Supabase's port 6543 hands each transaction a different connection, which loses the search_path set
            // above. The same host on port 5432 keeps one connection per client.
            String server = rest.substring(at + 1).replaceFirst("(pooler\\.supabase\\.com):6543", "$1:5432");
            String[] login = rest.substring(0, at).split(":", 2);
            return new Login("jdbc:postgresql://" + server, decode(login[0]), login.length > 1 ? decode(login[1]) : "");
        }
    }

    private static String decode(String s) {
        return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
