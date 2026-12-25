package jupas.data;

import jupas.data.ProgrammeWeight;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ProgrammeWeightRepository extends JpaRepository<ProgrammeWeight, Integer> {
    Optional<ProgrammeWeight> findByJupasCode(String jupasCode);
}
