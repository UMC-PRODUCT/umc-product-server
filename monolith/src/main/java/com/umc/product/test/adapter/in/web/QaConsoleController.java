package com.umc.product.test.adapter.in.web;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.umc.product.global.security.annotation.Public;

import io.swagger.v3.oas.annotations.Hidden;

/**
 * 비개발자가 Swagger 없이 매칭 리허설을 진행하는 화면. static/ 아래 두면 prod에서도 제공되므로 이 컨트롤러로만 낸다.
 */
@Controller
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
@Public
@Hidden
public class QaConsoleController {

    private static final Resource PAGE = new ClassPathResource("test-console/index.html");

    @GetMapping("/test/console")
    public ResponseEntity<Resource> console() {
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(PAGE);
    }
}
