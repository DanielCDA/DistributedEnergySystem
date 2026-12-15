package com.energia.coordinator;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** No eliminado da rede. Fica guardado na base de dados, por isso continua eliminado depois de um reinicio. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RemovedNode {

    @Id
    private String nodeId;

    private long removedAtMillis;
}
