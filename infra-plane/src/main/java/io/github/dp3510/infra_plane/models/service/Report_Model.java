package io.github.dp3510.infra_plane.models.service;
// java
import java.util.List;
import java.util.ArrayList;
// mvn
// core
// sdk
// own

public class Report_Model {
    
    private String id;
    private List<Permissions_Model> permissions = new ArrayList<>();

    public Report_Model(
        String id,
        List<Permissions_Model> permissions
    ) {
        this.id = id;
        this.permissions = permissions;
    }

    public String getId() { return this.id; }
    public void setId(String id) { this.id = id; }

    public List<Permissions_Model> getPermissions() { return this.permissions; }
    public void setPermissions(List<Permissions_Model> permissions) { this.permissions = permissions; }
}
