package live.krikbuzz;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.boot.SpringApplication;

/** Runs the API with its own real Postgres in .localdb: {@code mvn spring-boot:test-run}. No Docker needed. */
public class LocalApplication {
    public static void main(String[] args) throws IOException {
        if (System.getenv("DATABASE_URL") == null) {
            var pg = EmbeddedPostgres.builder().setPort(54329).setDataDirectory(Path.of(".localdb"))
                    .setCleanDataDirectory(false).start();
            System.setProperty("krikbuzz.database-url", "postgresql://postgres:postgres@localhost:" + pg.getPort() + "/postgres");
        }
        if (System.getenv("ADMIN_EMAIL") == null) {
            System.setProperty("krikbuzz.admin-email", "admin@krikbuzz.test");
            System.setProperty("krikbuzz.admin-password", "local-admin-only");
        }
        SpringApplication.run(KrikbuzzApplication.class, args);
    }
}
