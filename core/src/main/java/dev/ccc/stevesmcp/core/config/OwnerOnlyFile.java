// Adapted from aomarai/minecraft-mcp (MIT), core/.../OwnerOnlyFile.java
package dev.ccc.stevesmcp.core.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Files that hold secrets (the token, the audit log) are readable and writable by their owner only: mode 0600
 * where the file system has POSIX modes, an owner-only ACL where it has ACLs. Where neither works a warning is
 * logged and the file keeps what its folder gave it.
 */
public final class OwnerOnlyFile {

    private static final System.Logger LOG = System.getLogger(OwnerOnlyFile.class.getName());

    private static final Set<PosixFilePermission> OWNER_ONLY =
            EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);

    private OwnerOnlyFile() {
    }

    /** Creates the file and its parent folders if needed and makes it owner-only, without touching its contents. */
    public static void prepare(Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        if (Files.getFileStore(parent).supportsFileAttributeView(PosixFileAttributeView.class)) {
            try {
                Files.createFile(file, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(OWNER_ONLY));
                return;
            } catch (java.nio.file.FileAlreadyExistsException ignored) {
                // The caller may pass an existing file; keep its contents.
            }
        } else {
            Files.writeString(file, "", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        restrict(file);
    }

    /** Removes access for everyone but the owner. Idempotent. */
    public static void restrict(Path file) {
        PosixFileAttributeView posix = Files.getFileAttributeView(file, PosixFileAttributeView.class);
        AclFileAttributeView acl = Files.getFileAttributeView(file, AclFileAttributeView.class);
        try {
            if (posix != null) {
                posix.setPermissions(OWNER_ONLY);
            } else if (acl != null) {
                AclEntry ownerOnly = AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(acl.getOwner())
                        .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build();
                acl.setAcl(List.of(ownerOnly));
            } else {
                warn(file, "the file system has neither POSIX modes nor ACLs");
            }
        } catch (IOException | RuntimeException e) {
            warn(file, (posix == null && acl != null ? "ACL update failed; check file permissions (icacls on Windows): "
                    : "permission update failed: ") + e);
        }
    }

    private static void warn(Path file, String why) {
        LOG.log(System.Logger.Level.WARNING,
                "Could not restrict {0} to its owner, so others who can read its folder may be able to read it: {1}",
                file, why);
    }
}
