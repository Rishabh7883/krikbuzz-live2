package live.krikbuzz.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseConfigTest {
    @ParameterizedTest
    @ValueSource(strings = {"postgresql://postgres.ref:se@cret:1@pool.example.com:5432/postgres",
            "postgres://postgres.ref:se%40cret%3A1@pool.example.com:5432/postgres"})
    void readsAPasswordWithSymbolsEncodedOrNot(String url) {
        assertThat(DatabaseConfig.Login.parse(url)).isEqualTo(
                new DatabaseConfig.Login("jdbc:postgresql://pool.example.com:5432/postgres", "postgres.ref", "se@cret:1"));
    }

    @Test
    void movesSupabaseFromTheTransactionPoolerToTheSessionPooler() {
        assertThat(DatabaseConfig.Login.parse("postgresql://postgres.ref:pw@aws-1-x.pooler.supabase.com:6543/postgres").jdbcUrl())
                .isEqualTo("jdbc:postgresql://aws-1-x.pooler.supabase.com:5432/postgres");
        assertThat(DatabaseConfig.Login.parse("postgresql://u:pw@db.example.com:6543/postgres").jdbcUrl())
                .isEqualTo("jdbc:postgresql://db.example.com:6543/postgres");
    }
}
