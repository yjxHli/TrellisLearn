package com.trellislearn.identity.infrastructure;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface IdentityMapper {

    @Select("SELECT id, username, password_hash AS passwordHash, password_changed_at AS passwordChangedAt, "
            + "totp_enabled AS totpEnabled, totp_secret_ciphertext AS totpSecretCiphertext, "
            + "totp_secret_key_group_id AS totpSecretKeyGroupId, totp_secret_key_version_id AS totpSecretKeyVersionId, "
            + "totp_confirmed_at AS totpConfirmedAt, created_at AS createdAt, updated_at AS updatedAt "
            + "FROM owner_account ORDER BY id LIMIT 1")
    IdentityDbRows.OwnerAccountDb findFirstOwner();

    @Select("SELECT id, username, password_hash AS passwordHash, password_changed_at AS passwordChangedAt, "
            + "totp_enabled AS totpEnabled, totp_secret_ciphertext AS totpSecretCiphertext, "
            + "totp_secret_key_group_id AS totpSecretKeyGroupId, totp_secret_key_version_id AS totpSecretKeyVersionId, "
            + "totp_confirmed_at AS totpConfirmedAt, created_at AS createdAt, updated_at AS updatedAt "
            + "FROM owner_account WHERE username = #{username} LIMIT 1")
    IdentityDbRows.OwnerAccountDb findOwnerByUsername(@Param("username") String username);

    @Insert("INSERT INTO owner_account (username, password_hash, password_changed_at, totp_enabled, "
            + "totp_secret_ciphertext, totp_secret_key_group_id, totp_secret_key_version_id, totp_confirmed_at, "
            + "created_at, updated_at) VALUES (#{username}, #{passwordHash}, #{now}, #{totpEnabled}, "
            + "#{totpSecretCiphertext}, #{keyGroupId}, #{keyVersionId}, #{totpConfirmedAt}, #{now}, #{now})")
    int insertOwner(@Param("username") String username, @Param("passwordHash") String passwordHash,
                    @Param("totpEnabled") boolean totpEnabled,
                    @Param("totpSecretCiphertext") String totpSecretCiphertext,
                    @Param("keyGroupId") Long keyGroupId, @Param("keyVersionId") Long keyVersionId,
                    @Param("totpConfirmedAt") LocalDateTime totpConfirmedAt,
                    @Param("now") LocalDateTime now);

    @Update("UPDATE owner_account SET password_hash = #{passwordHash}, password_changed_at = #{now}, "
            + "updated_at = #{now} WHERE id = #{ownerId}")
    int updateOwnerPassword(@Param("ownerId") long ownerId, @Param("passwordHash") String passwordHash,
                            @Param("now") LocalDateTime now);

    @Update("UPDATE owner_account SET totp_enabled = 0, totp_secret_ciphertext = NULL, "
            + "totp_secret_key_group_id = NULL, totp_secret_key_version_id = NULL, totp_confirmed_at = NULL, "
            + "updated_at = #{now} WHERE id = #{ownerId}")
    int disableTotp(@Param("ownerId") long ownerId, @Param("now") LocalDateTime now);

    @Insert("INSERT INTO auth_session (public_id, session_token_hash, created_at, last_seen_at, expires_at) "
            + "VALUES (#{publicId}, #{tokenHash}, #{createdAt}, #{lastSeenAt}, #{expiresAt})")
    int insertSession(@Param("publicId") byte[] publicId, @Param("tokenHash") String tokenHash,
                      @Param("createdAt") LocalDateTime createdAt, @Param("lastSeenAt") LocalDateTime lastSeenAt,
                      @Param("expiresAt") LocalDateTime expiresAt);

    @Select("SELECT id, public_id AS publicId, session_token_hash AS tokenHash, created_at AS createdAt, "
            + "last_seen_at AS lastSeenAt, expires_at AS expiresAt, revoked_at AS revokedAt, "
            + "revocation_reason AS revocationReason FROM auth_session WHERE session_token_hash = #{tokenHash} LIMIT 1")
    IdentityDbRows.AuthSessionDb findSessionByTokenHash(@Param("tokenHash") String tokenHash);

    @Update("UPDATE auth_session SET last_seen_at = #{lastSeenAt} WHERE id = #{sessionId}")
    int updateSessionLastSeen(@Param("sessionId") long sessionId, @Param("lastSeenAt") LocalDateTime lastSeenAt);

    @Update("UPDATE auth_session SET revoked_at = #{revokedAt}, revocation_reason = #{reason} "
            + "WHERE id = #{sessionId} AND revoked_at IS NULL")
    int revokeSession(@Param("sessionId") long sessionId, @Param("revokedAt") LocalDateTime revokedAt,
                      @Param("reason") String reason);

    @Update("UPDATE auth_session SET revoked_at = #{revokedAt}, revocation_reason = #{reason} "
            + "WHERE revoked_at IS NULL")
    int revokeAllSessions(@Param("revokedAt") LocalDateTime revokedAt, @Param("reason") String reason);

    @Insert("INSERT INTO auth_event (event_type, result_status, failure_category, occurred_at, session_id, "
            + "metadata_redacted) VALUES (#{eventType}, #{resultStatus}, #{failureCategory}, #{occurredAt}, "
            + "#{sessionId}, #{metadataJson})")
    int insertAuthEvent(@Param("eventType") String eventType, @Param("resultStatus") String resultStatus,
                        @Param("failureCategory") String failureCategory,
                        @Param("occurredAt") LocalDateTime occurredAt, @Param("sessionId") Long sessionId,
                        @Param("metadataJson") String metadataJson);

    @Select("SELECT id FROM key_group WHERE group_code = #{groupCode} LIMIT 1")
    Long findKeyGroupId(@Param("groupCode") String groupCode);

    @Insert("INSERT INTO key_group (group_code, deletion_domain, key_version, key_reference, rotation_status, "
            + "migration_status, created_at, updated_at) VALUES (#{groupCode}, 'owner_credential', 1, "
            + "#{keyReference}, 'none', 'none', #{now}, #{now})")
    int insertKeyGroup(@Param("groupCode") String groupCode, @Param("keyReference") String keyReference,
                       @Param("now") LocalDateTime now);

    @Select("SELECT id FROM key_version WHERE key_group_id = #{groupId} AND key_version = 1 LIMIT 1")
    Long findKeyVersionId(@Param("groupId") long groupId);

    @Insert("INSERT INTO key_version (key_group_id, key_version, key_reference, status, migration_status, "
            + "migration_verified_at, migration_verified_basis, activated_at) "
            + "VALUES (#{groupId}, 1, #{keyReference}, 'active', 'completed', #{now}, "
            + "'initial_owner_credential_key', #{now})")
    int insertKeyVersion(@Param("groupId") long groupId, @Param("keyReference") String keyReference,
                         @Param("now") LocalDateTime now);

    @Insert("INSERT INTO recovery_code (owner_account_id, code_hash, created_at) VALUES (#{ownerId}, #{codeHash}, #{now})")
    int insertRecoveryCode(@Param("ownerId") long ownerId, @Param("codeHash") String codeHash,
                           @Param("now") LocalDateTime now);

    @Select("SELECT id, owner_account_id AS ownerAccountId, code_hash AS codeHash, used_at AS usedAt, "
            + "created_at AS createdAt FROM recovery_code WHERE owner_account_id = #{ownerId} ORDER BY id")
    List<IdentityDbRows.RecoveryCodeDb> findRecoveryCodes(@Param("ownerId") long ownerId);

    @Update("UPDATE recovery_code SET used_at = #{now} WHERE id = #{codeId} AND used_at IS NULL")
    int markRecoveryCodeUsed(@Param("codeId") long codeId, @Param("now") LocalDateTime now);

    @Update("UPDATE recovery_code SET used_at = #{now} WHERE owner_account_id = #{ownerId} AND used_at IS NULL")
    int markAllRecoveryCodesUsed(@Param("ownerId") long ownerId, @Param("now") LocalDateTime now);
}
