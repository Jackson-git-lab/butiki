package ci.butiki.identity.web;

import ci.butiki.identity.otp.OtpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@Tag(name = "Session")
class SignInMethodsController {

    record SignInMethods(boolean phone) {}

    private final OtpService otp;

    SignInMethodsController(OtpService otp) {
        this.otp = otp;
    }

    @GetMapping("/methods")
    @Operation(
            summary = "Moyens de connexion ouverts",
            description = "phone faux : aucun SMS ne peut partir, les écrans ne proposent pas le téléphone.")
    SignInMethods methods() {
        return new SignInMethods(otp.smsAvailable());
    }
}
