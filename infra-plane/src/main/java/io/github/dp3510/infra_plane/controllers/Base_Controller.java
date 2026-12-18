package io.github.dp3510.infra_plane.controllers;
// java
// mvn
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
// core
// own
import io.github.dp3510.infra_plane.modules.EndPointModule;
import io.github.dp3510.infra_plane.services.Base_Service;


@RestController
@RequestMapping(EndPointModule.ROOT_END_POINT)
public class Base_Controller {

    @GetMapping("/status")
    public String status() {
        return Base_Service.status();
    }
}
