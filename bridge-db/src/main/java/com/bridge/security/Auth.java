package com.bridge.security;

import com.bridge.models.service.Service_Model;
import java.util.Optional;

public class Auth {

    public static boolean service(Optional<Service_Model> optionalService, String AUTH_HASH_KEY) {
        if (optionalService.isEmpty()) return false;
        
        return AUTH_HASH_KEY.equals(optionalService.get().getAUTH_HASH_KEY());
    }
}
