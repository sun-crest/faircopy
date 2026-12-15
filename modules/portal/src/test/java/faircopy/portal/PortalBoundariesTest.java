package faircopy.portal;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import faircopy.spec.links.PortalLinks;
import org.junit.jupiter.api.Test;

class PortalBoundariesTest {

  @Test
  void portalDoesNotReadDraftsOrTheImportPort() {
    JavaClasses portal = new ClassFileImporter().importPackages("faircopy.portal");
    noClasses()
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage(
            "faircopy.content.draft..",
            "faircopy.search.draft..",
            "faircopy.spec.importport..",
            "io.swagger..",
            "com.fasterxml.jackson..")
        .check(portal);
  }

  @Test
  void portalLinkTargetsDoNotReadDrafts() {
    JavaClasses links = new ClassFileImporter().importClasses(PortalLinks.class);
    noClasses()
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("faircopy.content.draft..", "faircopy.search.draft..")
        .check(links);
  }
}
