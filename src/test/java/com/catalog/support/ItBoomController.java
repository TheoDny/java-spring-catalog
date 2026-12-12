package com.catalog.support;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Profile("it")
@RestController
@RequestMapping("/api/v1/__it")
public class ItBoomController {

    @GetMapping("/boom")
    public void boom() {
        throw new IllegalStateException("forced-it-failure");
    }
}
