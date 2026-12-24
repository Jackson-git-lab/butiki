package ci.butiki.commerce.tenancy;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** L'offre de la boutique ne comprend pas d'équipe : 403 {@code team.not-in-plan}. */
public class TeamNotInPlanException extends ErrorResponseException {

    public TeamNotInPlanException() {
        super(HttpStatus.FORBIDDEN, problem(), null);
    }

    private static ProblemDetail problem() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setTitle("L'offre de la boutique ne comprend pas d'équipe");
        problem.setProperty("code", "team.not-in-plan");
        return problem;
    }
}
