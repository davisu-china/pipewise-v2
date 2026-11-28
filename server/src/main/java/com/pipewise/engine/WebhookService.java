package com.pipewise.engine;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.WebhookDelivery;
import com.pipewise.engine.entity.WebhookSubscription;
import com.pipewise.engine.mapper.WebhookDeliveryMapper;
import com.pipewise.engine.mapper.WebhookSubscriptionMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;

@Service
public class WebhookService {

    private final WebhookSubscriptionMapper subscriptionMapper;
    private final WebhookDeliveryMapper deliveryMapper;

    @Value("${pipewise.webhook.allow-private:false}")
    private boolean allowPrivate;

    public WebhookService(WebhookSubscriptionMapper subscriptionMapper, WebhookDeliveryMapper deliveryMapper) {
        this.subscriptionMapper = subscriptionMapper;
        this.deliveryMapper = deliveryMapper;
    }

    public List<WebhookSubscription> list() {
        return subscriptionMapper.selectList(new QueryWrapper<WebhookSubscription>().orderByDesc("id"));
    }

    public WebhookDeliveryMapper deliveries() {
        return deliveryMapper;
    }

    public List<WebhookDelivery> recentDeliveries(Long subscriptionId) {
        var query = new QueryWrapper<WebhookDelivery>().orderByDesc("id").last("LIMIT 50");
        if (subscriptionId != null) query.eq("subscription_id", subscriptionId);
        return deliveryMapper.selectList(query);
    }

    public WebhookSubscription create(String url, String secret, List<String> eventTypes) {
        assertSafeUrl(url);
        WebhookSubscription subscription = new WebhookSubscription();
        subscription.setUrl(url);
        subscription.setSecret(secret == null || secret.isBlank() ? com.pipewise.common.Ids.shortId("whsec_") : secret);
        subscription.setEventTypes(Json.valueToTree(eventTypes == null ? List.of() : eventTypes));
        subscription.setActive(true);
        subscription.setCreatedAt(OffsetDateTime.now());
        subscriptionMapper.insert(subscription);
        return subscription;
    }

    public void delete(Long id) {
        subscriptionMapper.deleteById(id);
    }

    /** SSRF 防护：只允许 http(s)，且默认禁止内网 / 回环 / 链路本地地址 */
    public void assertSafeUrl(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (RuntimeException e) {
            throw ApiException.badRequest("订阅地址不合法");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw ApiException.badRequest("订阅地址必须是 http/https");
        }
        if (allowPrivate) return;
        try {
            InetAddress address = InetAddress.getByName(uri.getHost());
            if (address.isLoopbackAddress() || address.isSiteLocalAddress()
                    || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
                throw ApiException.badRequest("订阅地址不能指向内网");
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("订阅地址无法解析");
        }
    }

    public static String sign(String secret, String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return "sha256=" + HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public String pretty(WebhookSubscription s) {
        return Json.write(Json.valueToTree(s));
    }
}
