package com.springx.authdemo.database;

import com.springx.authdemo.support.PostgresTest;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.*;

class UserMigrationIntegrationTest extends PostgresTest {


    @Autowired
    JdbcTemplate jdbc;

    @Test
    void enforcesAccountAndTokenConstraints() {
        Long id = jdbc.queryForObject("""
                insert into users(email, password_hash) values ('alice@example.org', 'test') returning id
                """, Long.class);
        assertThatThrownBy(() -> jdbc.update("""
                insert into users(email, password_hash) values ('ALICE@example.org', 'test')
                """)).isInstanceOf(DataIntegrityViolationException.class);

        UUID family = UUID.randomUUID();
        String insert = """
                insert into refresh_tokens(user_id, token_hash, family_id, expires_at)
                values (?, ?, ?, now() + interval '30 days')
                """;
        jdbc.update(insert, id, "first", family);
        assertThatThrownBy(() -> jdbc.update(insert, id, "second", family))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(insert, id, "first", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("delete from users where id = ?", id);
        assertThat(jdbc.queryForObject("select count(*) from refresh_tokens where user_id = ?", Long.class, id))
                .isZero();
        assertThatThrownBy(() -> jdbc.update(insert, id, "third", family))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
