package com.example.adplatform.repository;

import com.example.adplatform.entity.ServeUserLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServeUserLockRepository extends JpaRepository<ServeUserLock, String> {
    @Modifying
    @Query(value = "insert into serve_user_lock (uid, updated_at) values (:uid, current_timestamp) "
        + "on conflict (uid) do update set updated_at = current_timestamp", nativeQuery = true)
    void acquirePostgres(@Param("uid") String uid);

    @Modifying
    @Query(value = "merge into serve_user_lock (uid, updated_at) key (uid) values (:uid, current_timestamp)",
        nativeQuery = true)
    void acquireH2(@Param("uid") String uid);
}
