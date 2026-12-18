package com.brightforth.auth.controllers;

import com.brightforth.auth.services.Settings;
import com.brightforth.auth.services.SocialProviders;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For admins: which sign-in providers have their keys, which are switched on, and the callback address to register. Never returns a key. */
@RestController
@RequestMapping("/api/v1/admin/social")
public class AdminSocialController {
    private final SocialProviders providers;
    private final Settings settings;

    public AdminSocialController(SocialProviders providers, Settings settings) {
        this.providers = providers;
        this.settings = settings;
    }

    @GetMapping
    public List<Map<String, Object>> status() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String p : SocialProviders.ALL) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("provider", p);
            m.put("clientIdSet", providers.hasId(p));
            m.put("secretSet", providers.hasSecret(p));
            m.put("enabled", settings.on("social." + p + ".enabled"));
            m.put("callbackUrl", providers.callbackUrl(p));
            out.add(m);
        }
        return out;
    }
}
