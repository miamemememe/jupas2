package jupas.data;

import jupas.data.Programme;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ProgrammeRepository extends JpaRepository<Programme, Integer> {
    Optional<Programme> findByJupasCode(String jupasCode);
    List<Programme> findByJupasCodeIn(List<String> jupasCodes);
}
