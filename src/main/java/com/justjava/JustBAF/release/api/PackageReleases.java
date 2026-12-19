package com.justjava.justbaf.release.api;
import com.justjava.justbaf.tenant.api.TenantScope;
import java.util.*;
public interface PackageReleases {
    PackageDraft create(TenantScope scope,ProcessBlueprint blueprint);
    PackageDraft revise(TenantScope scope,UUID id,long revision,ProcessBlueprint blueprint);
    PackageDraft draft(TenantScope scope,UUID id);
    List<PackageDraft> drafts(TenantScope scope);
    ScenarioReport test(TenantScope scope,UUID id,long revision,List<ProcessScenario> scenarios);
    void requestReview(TenantScope scope,UUID id,long revision,String checksum);
    void approve(TenantScope scope,UUID id,long revision,String checksum);
    PublishedPackage publish(TenantScope scope,UUID id,long revision,String checksum);
    void activate(TenantScope scope,UUID versionId);
    List<PublishedPackage> catalogue(TenantScope scope);
    PublishedPackage active(TenantScope scope,String key);
    PublishedPackage version(TenantScope scope,UUID id);
    List<ReleaseVersion> versions(TenantScope scope,String key);
}
