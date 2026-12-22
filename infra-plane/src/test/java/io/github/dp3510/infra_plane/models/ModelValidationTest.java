package io.github.dp3510.infra_plane.models;
// java
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
// mvn
import org.junit.jupiter.api.Test;
// core
import io.github.dp3510.core.tools.debugging.ProcessingResult;
import io.github.dp3510.core.tools.debugging.ProcessingResult.LogStatus;
// own
import io.github.dp3510.infra_plane.models.config.Config_Model;
import io.github.dp3510.infra_plane.models.service.Collection_Model;
import io.github.dp3510.infra_plane.models.service.DataBase_Model;
import io.github.dp3510.infra_plane.models.service.Permissions_Model;
import io.github.dp3510.infra_plane.models.service.Report_Model;
import io.github.dp3510.infra_plane.models.service.Service_Model;
import io.github.dp3510.infra_plane.models.service_report.ServiceReport_Model;
import io.github.dp3510.infra_plane.models.token.AllowedEndPoints_Model;
import io.github.dp3510.infra_plane.models.token.Token_Model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// POJO contract tests for every model under models/* (st-36): each
// validate() must reject its documented null fields with WARNING+false
// and accept a fully-populated instance with INFO+true; getters/
// setters round-trip; and Service_Model.sanitizedCopy (st-18) must
// strip authHashKey without mutating the source
public class ModelValidationTest {

    // CONFIG_MODEL
    @Test
    public void configModelValidateRejectsNullFields(
    ) {
        Config_Model model = new Config_Model();

        ProcessingResult<Boolean> noId = model.validate();
        assertFalse(noId.getSuccess());
        assertEquals(LogStatus.WARNING, noId.getLogStatus());
        assertEquals(Boolean.FALSE, noId.getData());

        model.setId("cfg-1");
        ProcessingResult<Boolean> noOwners = model.validate();
        assertFalse(noOwners.getSuccess());

        model.setOwners(new ArrayList<>());
        ProcessingResult<Boolean> noContent = model.validate();
        assertFalse(noContent.getSuccess());

        model.setContent(new HashMap<>());
        ProcessingResult<Boolean> valid = model.validate();
        assertTrue(valid.getSuccess());
        assertEquals(LogStatus.INFO, valid.getLogStatus());
        assertEquals(Boolean.TRUE, valid.getData());
    }

    @Test
    public void configModelConstructorAndAccessorsRoundTrip(
    ) {
        Map<String, Object> content = new HashMap<>();
        content.put("k", "v");
        List<String> owners = Arrays.asList("owner-1");

        Config_Model model = new Config_Model("cfg-1", true, owners, content);

        assertEquals("cfg-1", model.getId());
        assertTrue(model.getIsActive());
        assertSame(owners, model.getOwners());
        assertSame(content, model.getContent());
    }

    // SERVICE_MODEL
    @Test
    public void serviceModelValidateRejectsNullFields(
    ) {
        Service_Model model = new Service_Model();

        assertFalse(model.validate().getSuccess(), "null id must fail");

        model.setId("svc-1");
        assertFalse(model.validate().getSuccess(), "null authHashKey must fail");

        model.setAuthHashKey("hash");
        assertFalse(model.validate().getSuccess(), "null ownedConfigs must fail");

        model.setOwnedConfigs(new ArrayList<>());
        assertFalse(model.validate().getSuccess(), "null ownedServiceReports must fail");

        model.setOwnedServiceReports(new ArrayList<>());
        assertFalse(model.validate().getSuccess(), "null ownedTokens must fail");

        model.setOwnedTokens(new ArrayList<>());
        assertFalse(model.validate().getSuccess(), "null dataBases must fail");

        model.setDataBases(new ArrayList<>());
        ProcessingResult<Boolean> valid = model.validate();
        assertTrue(valid.getSuccess());
        assertEquals(LogStatus.INFO, valid.getLogStatus());
        assertEquals(Boolean.TRUE, valid.getData());
    }

    @Test
    public void serviceModelSanitizedCopyStripsAuthHashWithoutMutatingSource(
    ) {
        Service_Model source = new Service_Model(
            "svc-1", "secret-hash", true,
            new ArrayList<>(Arrays.asList("cfg-1")),
            new ArrayList<>(),
            new ArrayList<>(),
            new ArrayList<>());

        Service_Model copy = source.sanitizedCopy();

        assertNotNull(copy);
        assertEquals("svc-1", copy.getId());
        assertTrue(copy.getIsActive());
        assertNull(copy.getAuthHashKey(), "the sanitized copy must not carry the credential hash");
        // the source is untouched — internal security checks still see it
        assertEquals("secret-hash", source.getAuthHashKey());
        // list fields are shallow copies — mutating the copy's list must
        // not reach the source list
        copy.getOwnedConfigs().add("cfg-2");
        assertEquals(1, source.getOwnedConfigs().size());
        // the copy deliberately fails validate() — it must never be
        // persisted or used for authentication
        assertFalse(copy.validate().getSuccess());
    }

    // SERVICE_REPORT_MODEL
    @Test
    public void serviceReportModelValidateRejectsNullFields(
    ) {
        ServiceReport_Model model = new ServiceReport_Model();

        assertFalse(model.validate().getSuccess(), "null id must fail");

        model.setId("rep-1");
        assertFalse(model.validate().getSuccess(), "null owners must fail");

        model.setOwners(new ArrayList<>());
        assertFalse(model.validate().getSuccess(), "null content must fail");

        model.setContent(new HashMap<>());
        ProcessingResult<Boolean> valid = model.validate();
        assertTrue(valid.getSuccess());
        assertEquals(LogStatus.INFO, valid.getLogStatus());
    }

    // TOKEN_MODEL
    @Test
    public void tokenModelValidateRejectsNullFields(
    ) {
        Token_Model model = new Token_Model();

        assertFalse(model.validate().getSuccess(), "null id must fail");

        model.setId("tok-1");
        assertFalse(model.validate().getSuccess(), "null owners must fail");

        model.setOwners(new ArrayList<>());
        // the default ctor initializes allowedServicesMap to an empty
        // map — null it explicitly to reach the WARNING branch, which
        // fails with data=true (tokens may legitimately grant nothing)
        model.setAllowedServices(null);
        ProcessingResult<Boolean> nullMap = model.validate();
        assertFalse(nullMap.getSuccess());
        assertEquals(LogStatus.WARNING, nullMap.getLogStatus());
        assertEquals(Boolean.TRUE, nullMap.getData());

        model.setAllowedServices(new HashMap<>());
        ProcessingResult<Boolean> valid = model.validate();
        assertTrue(valid.getSuccess());
        assertEquals(LogStatus.INFO, valid.getLogStatus());
        assertEquals(Boolean.TRUE, valid.getData());
    }

    @Test
    public void tokenModelAllowedServicesRoundTrip(
    ) {
        Map<String, AllowedEndPoints_Model> allowed = new HashMap<>();
        allowed.put("svc-1", new AllowedEndPoints_Model(Arrays.asList("/infra-plane/services/fetch-by-id")));

        Token_Model model = new Token_Model("tok-1", true, Arrays.asList("owner-1"), allowed);

        assertEquals("tok-1", model.getId());
        assertTrue(model.getIsActive());
        assertSame(allowed, model.getAllowedServices());
    }

    // ALLOWED_END_POINTS_MODEL
    @Test
    public void allowedEndPointsModelValidate(
    ) {
        AllowedEndPoints_Model model = new AllowedEndPoints_Model();
        assertTrue(model.validate().getSuccess(), "default ctor initializes an empty list");

        model.setAllowedEndPoints(null);
        ProcessingResult<Boolean> nullList = model.validate();
        assertFalse(nullList.getSuccess());
        assertEquals(LogStatus.WARNING, nullList.getLogStatus());

        model.setAllowedEndPoints(new ArrayList<>());
        assertTrue(model.validate().getSuccess());
    }

    // COLLECTION_MODEL / DATA_BASE_MODEL — the nested permission tree
    @Test
    public void collectionModelValidateRejectsNullFields(
    ) {
        Collection_Model model = new Collection_Model();

        assertFalse(model.validate().getSuccess(), "null collectionName must fail");

        model.setCollectionName("configs");
        assertFalse(model.validate().getSuccess(), "null permissions must fail");

        model.setPermissions(new ArrayList<>());
        ProcessingResult<Boolean> valid = model.validate();
        assertTrue(valid.getSuccess());
        assertEquals(LogStatus.INFO, valid.getLogStatus());
    }

    @Test
    public void dataBaseModelValidateRejectsNullFields(
    ) {
        DataBase_Model model = new DataBase_Model();

        assertFalse(model.validate().getSuccess(), "null dataBaseName must fail");

        model.setDataBaseName("infra-db");
        assertFalse(model.validate().getSuccess(), "null collections must fail");

        model.setCollections(new ArrayList<>());
        ProcessingResult<Boolean> valid = model.validate();
        assertTrue(valid.getSuccess());
        assertEquals(LogStatus.INFO, valid.getLogStatus());
    }

    @Test
    public void permissionsEnumExposesTheDocumentedActions(
    ) {
        // the ACL vocabulary is fixed — pinning it catches accidental
        // renames that would silently change permission semantics
        assertEquals(3, Permissions_Model.values().length);
        assertNotNull(Permissions_Model.valueOf("READ"));
        assertNotNull(Permissions_Model.valueOf("WRITE"));
        assertNotNull(Permissions_Model.valueOf("DELETE"));
    }

    @Test
    public void reportModelAccessorsRoundTrip(
    ) {
        List<Permissions_Model> permissions = Arrays.asList(Permissions_Model.READ);
        Report_Model model = new Report_Model("rep-1", permissions);

        assertEquals("rep-1", model.getId());
        assertSame(permissions, model.getPermissions());

        model.setId("rep-2");
        assertEquals("rep-2", model.getId());
    }
}
