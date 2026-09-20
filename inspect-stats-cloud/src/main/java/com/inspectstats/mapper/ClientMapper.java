package com.inspectstats.mapper;

import com.inspectstats.entity.Client;
import org.apache.ibatis.annotations.*;

/**
 * Client Mapper (MyBatis).
 */
@Mapper
public interface ClientMapper {

    /**
     * 按客户端 ID 查询地端客户端。
     *
     * @param clientId 客户端唯一标识，对应 {@code clients.client_id}
     * @return 命中客户端；不存在时返回 {@code null}
     */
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

    /**
     * 按令牌哈希查询客户端，用于地端上报时的令牌校验。
     *
     * <p>只比对 {@code token_hash}，不比对明文 {@code api_token}，避免明文令牌参与查询。</p>
     *
     * @param tokenHash 令牌的哈希值，对应 {@code clients.token_hash}
     * @return 命中客户端；不存在时返回 {@code null}
     */
    @Select("SELECT * FROM clients WHERE token_hash = #{tokenHash}")
    Client findByTokenHash(String tokenHash);

    /**
     * 新增一个地端客户端。
     *
     * <p>自增主键 {@code id} 由数据库生成并回填到入参对象。</p>
     *
     * @param client 待写入的客户端；{@code client_id}、{@code client_name}、
     *               {@code api_token}、{@code token_hash} 在表中为 NOT NULL，不能传 null
     * @return 受影响行数，成功为 1
     */
    @Insert("INSERT INTO clients (client_id, client_name, api_token, token_hash, status, " +
            "owner_user_id, description, last_seen_at, created_at, updated_at) " +
            "VALUES (#{clientId}, #{clientName}, #{apiToken}, #{tokenHash}, #{status}, " +
            "#{ownerUserId}, #{description}, #{lastSeenAt}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Client client);

    /**
     * 刷新客户端最近活跃时间，地端每次上报成功后调用。
     *
     * <p>同时写入 {@code updated_at}；仅按 {@code client_id} 定位，客户端不存在时不会报错，
     * 只是返回 0 行受影响。</p>
     *
     * @param client 需携带 {@code clientId}、{@code lastSeenAt}、{@code updatedAt}
     * @return 受影响行数；客户端不存在时为 0
     */
    @Update("UPDATE clients SET last_seen_at = #{lastSeenAt}, updated_at = #{updatedAt} " +
            "WHERE client_id = #{clientId}")
    int updateLastSeen(Client client);
}
