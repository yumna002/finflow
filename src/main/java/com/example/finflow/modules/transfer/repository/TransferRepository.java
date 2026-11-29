package com.example.finflow.modules.transfer.repository;

import com.example.finflow.modules.transfer.entity.Transfer;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

//provide transfer persistence and participant-scoped history queries
public interface TransferRepository extends JpaRepository<Transfer, Long> {

    //find one transfer by its public reference
    Optional<Transfer> findByReference(String reference);

    //find transfers where the authenticated user owns either participant wallet
    @Query("""
        select transfer
        from Transfer transfer
        where transfer.senderWallet.user.id = :userId
            or transfer.receiverWallet.user.id = :userId
        """)
    Page<Transfer> findAllInvolvingUser(@Param("userId") Long userId, Pageable pageable);
}
