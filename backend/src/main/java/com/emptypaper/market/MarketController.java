package com.emptypaper.market;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class MarketController {
    private final JdbcClient db;

    public MarketController(JdbcClient db) { this.db = db; }

    public record Listing(
            @NotBlank @Size(max=150) String title,
            @NotNull @Size(max=3000) String description,
            @NotNull @Positive Long categoryId,
            @NotNull @PositiveOrZero @Digits(integer=10, fraction=2) BigDecimal price,
            @NotNull @Pattern(regexp="NEW|LIKE_NEW|GOOD|FAIR|POOR") String condition,
            @NotBlank @Size(max=100) String suburb,
            @NotNull @Pattern(regexp="ACT|NSW|NT|QLD|SA|TAS|VIC|WA") String state,
            @NotNull @Pattern(regexp="[0-9]{4}") String postcode) {}

    private static final String VIEW = """
        SELECT i.id, i.revision, i.title, i.description, i.price, i.condition, i.suburb, i.state, i.postcode,
               i.status, i.seller_id AS "sellerId", u.display_name AS seller, i.category_id AS "categoryId",
               c.name AS category, i.created_at AS "createdAt",
               (SELECT string_agg(p.id::text, ',' ORDER BY p.sort_order) FROM item_image p
                WHERE p.item_id=i.id) AS photos
        FROM item i JOIN app_user u ON u.id=i.seller_id JOIN category c ON c.id=i.category_id
        """;

    @GetMapping("/categories")
    List<Map<String,Object>> categories() {
        return db.sql("SELECT id, name, slug FROM category WHERE active ORDER BY id").query().listOfRows();
    }

    @GetMapping("/items")
    List<Map<String,Object>> browse(@RequestParam(defaultValue="") String kw,
            @RequestParam(defaultValue="0") long category, @RequestParam(defaultValue="") String state,
            @RequestParam(defaultValue="newest") String sort, @RequestParam(defaultValue="0") int page) {
        String order = switch (sort) {
            case "low" -> "i.price ASC, i.id DESC";
            case "high" -> "i.price DESC, i.id DESC";
            default -> "i.id DESC";
        };
        return db.sql(VIEW + """
                WHERE i.status='ACTIVE' AND (:category=0 OR i.category_id=:category)
                AND (:state='' OR i.state=:state)
                AND strpos(lower(concat_ws(' ',i.title,i.description,i.suburb,i.postcode,c.name)), lower(:kw))>0
                ORDER BY
                """ + order + " LIMIT 20 OFFSET :offset")
                .param("kw", kw.strip()).param("category", category).param("state", state)
                .param("offset", Math.max(0L, page) * 20L).query().listOfRows();
    }

    @GetMapping("/me/items")
    List<Map<String,Object>> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql(VIEW + " WHERE i.seller_id=? AND i.status<>'REMOVED' ORDER BY i.id DESC")
                .param(user(jwt)).query().listOfRows();
    }

    @GetMapping("/items/{id}")
    Map<String,Object> detail(@PathVariable long id) {
        return db.sql(VIEW + " WHERE i.id=? AND i.status IN ('ACTIVE','SOLD')")
                .param(id).query().listOfRows().stream().findFirst().orElseThrow(MarketController::missing);
    }

    @GetMapping(value="/photos/{id}", produces=MediaType.IMAGE_JPEG_VALUE)
    byte[] photo(@PathVariable long id) {
        return db.sql("""
                SELECT p.jpeg FROM item_image p JOIN item i ON i.id=p.item_id
                WHERE p.id=? AND i.status IN ('ACTIVE','SOLD')
                """).param(id).query((rs, n) -> rs.getBytes(1)).optional().orElseThrow(MarketController::missing);
    }

    @PostMapping(value="/items", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String,Object> publish(@AuthenticationPrincipal Jwt jwt, @Valid @RequestPart("item") Listing item,
            @RequestPart("photos") List<MultipartFile> files) {
        if (files.isEmpty() || files.size()>4) throw bad("Choose 1 to 4 photos");
        checkCategory(item);
        long id = db.sql("""
                INSERT INTO item(seller_id,category_id,title,description,price,condition,suburb,state,postcode,status)
                VALUES(?,?,?,?,?,?,?,?,?,'ACTIVE') RETURNING id
                """).params(user(jwt),item.categoryId(),item.title().strip(),item.description().strip(),
                        item.price(),item.condition(),item.suburb().strip(),item.state(),item.postcode())
                .query(Long.class).single();
        for (int n=0; n<files.size(); n++) {
            db.sql("INSERT INTO item_image(item_id,object_key,sort_order,jpeg) VALUES(?,?,?,?)")
                    .params(id,UUID.randomUUID()+".jpg",n,Photo.jpeg(files.get(n))).update();
        }
        return detail(id);
    }

    private void checkCategory(Listing item) {
        if (!db.sql("SELECT EXISTS(SELECT 1 FROM category WHERE id=? AND active FOR SHARE)").param(item.categoryId())
                .query(Boolean.class).single()) throw bad("Choose an available category");
    }

    @PutMapping("/items/{id}")
    @Transactional
    Map<String,Object> edit(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                            @RequestParam long revision, @Valid @RequestBody Listing item) {
        checkCategory(item);
        int changed = db.sql("""
                UPDATE item SET title=?, description=?, category_id=?, price=?, condition=?,
                                suburb=?, state=?, postcode=?, updated_at=now(), revision=revision+1
                WHERE id=? AND seller_id=? AND status='ACTIVE' AND revision=?
                """).params(item.title().strip(), item.description().strip(), item.categoryId(),
                        item.price(), item.condition(), item.suburb().strip(), item.state(),
                        item.postcode(), id, user(jwt), revision).update();
        if (changed == 0) {
            boolean own = db.sql("SELECT EXISTS(SELECT 1 FROM item WHERE id=? AND seller_id=? AND status<>'REMOVED')")
                    .params(id, user(jwt)).query(Boolean.class).single();
            if (!own) throw missing();
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This listing changed. Reopen it to check the latest details before editing.");
        }
        return detail(id);
    }

    @PatchMapping("/items/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void status(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @RequestParam String status) {
        if (!List.of("ACTIVE","SOLD","REMOVED").contains(status)) throw bad("Unknown status");
        int changed = db.sql("""
                UPDATE item SET status=?, updated_at=now(), revision=revision+1 WHERE id=? AND seller_id=? AND status IN ('ACTIVE','SOLD')
                """).params(status,id,user(jwt)).update();
        if (changed==0) throw missing();
    }

    static long user(Jwt jwt) { return Long.parseLong(jwt.getSubject()); }
    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing unavailable");
    }
    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
