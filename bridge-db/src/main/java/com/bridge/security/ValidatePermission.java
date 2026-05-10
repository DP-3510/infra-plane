package com.bridge.security;

import com.bridge.models.service.Collection_Model;
import com.bridge.models.service.DataBase_Model;
import com.bridge.models.service.Permissions_Model;
import com.bridge.models.service.Service_Model;
import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;

import java.util.ArrayList;
import java.util.List;

public class ValidatePermission {

    public static Universal_DTO<Boolean> service(Service_Model requestMakerService, 
        Permissions_Model requiredPermission, String requiredDataBase, String requiredCollection
    ) {
        if (requestMakerService == null) 
            return Universal_DTO.error(LogStatus.WARNING, "[requestMakerService] is null, can`t proceed.");

        if (requiredPermission == null)
            return Universal_DTO.error(LogStatus.WARNING, "[requiredPermission] is null, can`t proceed.");
        
        if (requiredDataBase == null) 
            return Universal_DTO.error(LogStatus.WARNING, "[requiredDataBase] is null, can`t proceed.");
        
        if (requiredCollection == null)
            return Universal_DTO.error(LogStatus.WARNING, "[requiredCollection] is null, can`t proceed.");

        List<DataBase_Model> dataBases = requestMakerService.getDataBases();
        if (dataBases == null)
            return Universal_DTO.error(LogStatus.WARNING, "[dataBases] is null.");
        
        for (int i = 0; i < dataBases.size(); i++) {
            if (dataBases.get(i).getDataBaseName().equals(requiredDataBase)) {
                List<Collection_Model> collections = new ArrayList<>();
                collections = dataBases.get(i).getCollections();
                for (int j = 0; j < collections.size(); j++) {                    
                    if (collections.get(j).getCollectionName().equals(requiredCollection)) {
                        if (collections.get(j).getPermissions().contains(requiredPermission)) return Universal_DTO.success(true);
                    }
                }
            }

        }
        return Universal_DTO.error(LogStatus.WARNING,  "Failed.", false);
    }
}
