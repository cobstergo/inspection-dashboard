package com.inspectstats.mapper;

import com.inspectstats.entity.Client;
import org.apache.ibatis.annotations.*;

/**
 * Client Mapper (MyBatis).
 */
@Mapper
public interface ClientMapper {

    @Select("SELECT * FROM clients WHERE client_id = #{clientId}")
    @Results(id = "clientResult", value = {
        @Result(property = "clientId", column = "client_id"),
        @Result(property = "clientName", column = "client_name"),
        @Result(property = "apiToken", column = "api_token"),
        @Result(property = "tokenHash", column = "token_hash"),
        @Result(property = "ownerUserId", column = "owner_user_id"),
        @Result(property = "lastSeenAt", column = "last_seen_at"),
        @Result(property = "createdAt", column = "created_at"),
        @Result(property = "updatedAt", column = "updated_at")
    })
    Client findByClientId(String clientId);

    @Select("SELECT * FROM clients WHERE token_hash = #{tokenHash}")
    Client findByTokenHash(String tokenHash);

    @Insert("INSERT INTO clients (client_id, client_name, api_token, token_hash, status, " +
            "owner_user_id, description, last_seen_at, created_at, updated_at) " +
            "VALUES (#{clientId}, #{clientName}, #{apiToken}, #{tokenHash}, #{status}, " +
            "#{ownerUserId}, #{description}, #{lastSeenAt}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Client client);

    @Update("UPDATE clients SET last_seen_at = #{lastSeenAt}, updated_at = #{updatedAt} " +
            "WHERE client_id = #{clientId}")
    int updateLastSeen(Client client);
}
