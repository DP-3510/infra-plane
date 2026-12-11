package io.github.dp3510.infra_plane.controllers;
// java
// mvn
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
// core
// own
import io.github.dp3510.infra_plane.additional_modules.configs.EndPointConfigurations;
import io.github.dp3510.infra_plane.services.Base_Service;


@RestController
@RequestMapping(EndPointConfigurations.ROOT_END_POINT)
public class Base_Controller {
    private Base_Service baseService;

    public Base_Controller() { baseService = new Base_Service(); }

    @GetMapping("/status")
    public String status() {
        return baseService.status();
    }
}
