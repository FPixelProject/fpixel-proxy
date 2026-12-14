package net.fpixel.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.fpixel.bridge.identity.DisplayNameService;
import net.fpixel.bridge.identity.IdentityResolver;
import net.fpixel.bridge.identity.LegacyIdentity;
import org.junit.jupiter.api.Test;

class IdentityResolverTest {
  @Test
  void stripsJavaBedrockAndDotPrefixesCleanly() {
    assertEquals("JayV", IdentityResolver.stripPrefixes(".JayV"));
    assertEquals("JayV", IdentityResolver.stripPrefixes("..JayV"));
    assertEquals("JayV", IdentityResolver.stripPrefixes("[Bedrock] .JayV"));
    assertEquals("JayV", IdentityResolver.stripPrefixes("[Java] JayV"));
    assertEquals("JayV", DisplayNameService.canonicalDisplayName("[Bedrock] .JayV"));
  }

  @Test
  void resolvesJavaUuidAndFloodgateBedrockXuid() {
    UUID javaUuid = UUID.fromString("550E8400-E29B-41D4-A716-446655440000");
    LegacyIdentity javaId = IdentityResolver.resolve(javaUuid, "[Java] JayV");
    assertEquals("java", javaId.clientType());
    assertEquals("550e8400-e29b-41d4-a716-446655440000", javaId.legacyUuid());
    assertEquals("JayV", javaId.cleanedUsername());

    // XUID 2535412345678901 -> 0x000901f2775f1835 -> 00000000-0000-0000-0009-01f2775f1835
    UUID floodgateUuid = new UUID(0L, 2535412345678901L);
    assertTrue(IdentityResolver.extractFloodgateXuid(floodgateUuid).isPresent());
    assertEquals("2535412345678901", IdentityResolver.extractFloodgateXuid(floodgateUuid).get());

    LegacyIdentity bedrockId = IdentityResolver.resolve(floodgateUuid, ".JayV");
    assertEquals("bedrock", bedrockId.clientType());
    assertEquals("2535412345678901", bedrockId.legacyUuid());
    assertEquals(".JayV", bedrockId.externalUsername());
    assertEquals("JayV", bedrockId.cleanedUsername());
  }
}
