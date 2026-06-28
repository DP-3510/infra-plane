package bridge_db.controllers;
// java
// spring
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
// core
// own
import bridge_db.additional_modules.configs.EndPoints_Configurations;
import bridge_db.services.Base_Service;


@RestController
@RequestMapping(EndPoints_Configurations.ROOT_END_POINT)
public class Base_Controller {
    private Base_Service baseService;

    public Base_Controller() { baseService = new Base_Service(); }

    @GetMapping("/status")
    public String status() {
        return baseService.status();
    }
}
