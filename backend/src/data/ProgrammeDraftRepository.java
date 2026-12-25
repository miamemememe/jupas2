package jupas.data;

import jupas.data.ProgrammeDraft;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProgrammeDraftRepository extends JpaRepository<ProgrammeDraft, Long> {
    List<ProgrammeDraft> findByReviewStatus(String reviewStatus);
}
