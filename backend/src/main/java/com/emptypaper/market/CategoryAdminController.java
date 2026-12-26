package com.emptypaper.market;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/categories")
@SecurityRequirement(name = "bearerAuth")
public class CategoryAdminController {
    private final JdbcClient db;

    public CategoryAdminController(JdbcClient db) { this.db = db; }

    public record Name(@NotBlank @Size(max = 100) String name) {}

    // SecurityConfig checks the token. Also honour role revocation before the token expires.
    private void requireAdmin(Jwt jwt) {
        if (!db.sql("SELECT EXISTS(SELECT 1 FROM app_user WHERE id=? AND role='ADMIN')")
                .param(MarketController.user(jwt)).query(Boolean.class).single()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin access required");
        }
    }

    @GetMapping
    List<Map<String,Object>> list(@AuthenticationPrincipal Jwt jwt) {
        requireAdmin(jwt);
        return db.sql("""
                SELECT c.id,c.name,c.slug,c.active,
                    (SELECT count(*) FROM item WHERE category_id=c.id) AS listings
                FROM category c ORDER BY c.active DESC,c.id
                """).query().listOfRows();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String,Object> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Name input) {
        requireAdmin(jwt);
        return db.sql("INSERT INTO category(name,slug) VALUES(?,?) RETURNING id,name,slug,active")
                .params(input.name().strip(), "category-"+UUID.randomUUID()).query().singleRow();
    }

    @PutMapping("/{id}")
    Map<String,Object> rename(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                              @Valid @RequestBody Name input) {
        requireAdmin(jwt);
        return db.sql("UPDATE category SET name=? WHERE id=? RETURNING id,name,slug,active")
                .params(input.name().strip(),id).query().listOfRows().stream().findFirst()
                .orElseThrow(CategoryAdminController::missing);
    }

    @PatchMapping("/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void availability(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestParam boolean active) {
        requireAdmin(jwt);
        // Serialize availability changes and wait for concurrent uploads holding FOR SHARE.
        var enabled = db.sql("SELECT id, active FROM category ORDER BY id FOR UPDATE")
                .query((rs,n) -> Map.entry(rs.getLong(1),rs.getBoolean(2))).list();
        boolean current = enabled.stream().filter(e -> e.getKey()==id).findFirst()
                .orElseThrow(CategoryAdminController::missing).getValue();
        if (current == active) return;
        if (!active) {
            if (enabled.stream().filter(Map.Entry::getValue).count() == 1)
                throw conflict("Keep at least one category available.");
            if (db.sql("""
                    SELECT EXISTS(SELECT 1 FROM item WHERE category_id=?)
                        OR EXISTS(SELECT 1 FROM category WHERE parent_id=?)
                    """).params(id,id).query(Boolean.class).single())
                throw conflict("Categories with listings or subcategories must stay available.");
        }
        db.sql("UPDATE category SET active=? WHERE id=?").params(active,id).update();
    }

    @ExceptionHandler(DuplicateKeyException.class)
    org.springframework.http.ProblemDetail duplicate() {
        return org.springframework.http.ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "That name is already in use. Check inactive categories too.");
    }

    private static ResponseStatusException conflict(String detail) {
        return new ResponseStatusException(HttpStatus.CONFLICT,detail);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,"Category not found");
    }
}
