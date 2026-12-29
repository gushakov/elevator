package com.github.elevator.infrastructure.adapter.persistence;

import lombok.Value;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A row of {@code pending_call}: the floor a pending call was made from.
 */
@Value
@Table("pending_call")
public class PendingCallDbEntity {

    @Id
    Integer floor;

}
