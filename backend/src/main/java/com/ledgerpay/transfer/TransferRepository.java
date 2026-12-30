package com.ledgerpay.transfer;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
    List<Transfer> findByFromAccountIdOrToAccountIdOrderByIdDesc(Long fromAccountId, Long toAccountId, Pageable page);
}
