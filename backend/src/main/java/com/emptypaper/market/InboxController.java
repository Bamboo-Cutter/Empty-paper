package com.emptypaper.market;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

import static com.emptypaper.market.MarketController.*;

@RestController
@RequestMapping("/api")
public class InboxController {
    private final JdbcClient db;

    public InboxController(JdbcClient db) { this.db = db; }

    public record Message(@NotBlank @Size(max=1000) String body) {}

    @GetMapping("/inbox")
    List<Map<String,Object>> inbox(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
            SELECT * FROM (
              SELECT DISTINCT ON (e.item_id,e.buyer_id)
                     e.item_id AS "itemId", e.buyer_id AS "buyerId", i.title, i.status, e.body, e.id,
                     CASE WHEN e.buyer_id=:uid THEN s.display_name ELSE b.display_name END AS partner
              FROM enquiry e JOIN item i ON i.id=e.item_id JOIN app_user b ON b.id=e.buyer_id
              JOIN app_user s ON s.id=i.seller_id
              WHERE e.buyer_id=:uid OR i.seller_id=:uid
              ORDER BY e.item_id,e.buyer_id,e.id DESC
            ) threads ORDER BY id DESC
            """).param("uid",user(jwt)).query().listOfRows();
    }

    @GetMapping("/inbox/{item}/{buyer}")
    List<Map<String,Object>> thread(@AuthenticationPrincipal Jwt jwt, @PathVariable long item,
                                    @PathVariable long buyer) {
        return db.sql("""
            SELECT e.id,e.body,e.sender_id AS "senderId",e.created_at AS "createdAt"
            FROM enquiry e JOIN item i ON i.id=e.item_id
            WHERE e.item_id=? AND e.buyer_id=? AND ? IN (i.seller_id,e.buyer_id)
            ORDER BY e.id
            """).params(item,buyer,user(jwt)).query().listOfRows();
    }

    @PostMapping("/inbox/{item}/{buyer}")
    @ResponseStatus(HttpStatus.CREATED)
    void send(@AuthenticationPrincipal Jwt jwt, @PathVariable long item,
              @PathVariable long buyer, @Valid @RequestBody Message message) {
        int inserted = db.sql("""
            INSERT INTO enquiry(item_id,buyer_id,sender_id,body)
            SELECT i.id,:buyer,:uid,:body FROM item i
            WHERE i.id=:item AND i.status='ACTIVE' AND i.seller_id<>:buyer
            AND (:uid=:buyer OR (i.seller_id=:uid AND EXISTS (
                SELECT 1 FROM enquiry WHERE item_id=i.id AND buyer_id=:buyer)))
            """).param("buyer",buyer).param("uid",user(jwt)).param("item",item)
                .param("body",message.body().strip()).update();
        if (inserted==0) throw missing();
    }
}
