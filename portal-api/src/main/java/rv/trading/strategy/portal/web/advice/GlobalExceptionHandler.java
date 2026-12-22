package rv.trading.strategy.portal.web.advice;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import rv.trading.strategy.contracts.InternalApiPaths;
import rv.trading.strategy.contracts.validation.BusinessValidationException;
import rv.trading.strategy.portal.exception.ResourceNotFoundException;

import java.net.URI;
import java.util.Objects;

@ControllerAdvice
public class GlobalExceptionHandler {
    private static final String HTMX_REQUEST = "HX-Request";

    private static final String HTMX_RETARGET = "HX-Retarget";

    private static final String ERROR_TARGET = "#global-error";

    private static final String ERROR_ATTRIBUTE = "errorMessage";

    private static final String FALLBACK_LOCATION = "/dashboard";

    @ExceptionHandler({BindException.class, MethodArgumentNotValidException.class,
            ConstraintViolationException.class, IllegalArgumentException.class,
            DataIntegrityViolationException.class, ResponseStatusException.class,
            MethodArgumentTypeMismatchException.class, TypeMismatchException.class,
            BusinessValidationException.class, ResourceNotFoundException.class})
    public Object handleException(Exception exception,
                                  HttpServletRequest request,
                                  HttpServletResponse response,
                                  RedirectAttributes redirectAttributes) {
        HttpStatusCode status = status(exception);
        String message = message(exception);
        if (isInternalRequest(request) || prefersJson(request)) {
            ProblemDetail problem = ProblemDetail.forStatus(status);
            problem.setDetail(message);
            if (exception instanceof BusinessValidationException businessValidationException) {
                problem.setProperty("errorCode", businessValidationException.getErrorCode());
            }
            return ResponseEntity.status(status).body(problem);
        }
        if (request.getHeader(HTMX_REQUEST) != null) {
            response.setHeader(HTMX_RETARGET, ERROR_TARGET);
            ModelAndView result = new ModelAndView("fragments/layout :: errorAlert");
            result.addObject(ERROR_ATTRIBUTE, message);
            result.setStatus(status);
            return result;
        }
        redirectAttributes.addFlashAttribute(ERROR_ATTRIBUTE, message);
        return "redirect:" + safeReferer(request);
    }

    private boolean isInternalRequest(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        return path != null && (path.equals(InternalApiPaths.INTERNAL)
                || path.startsWith(InternalApiPaths.INTERNAL + "/"));
    }

    private boolean prefersJson(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        if (accept == null || accept.isBlank()) {
            return false;
        }
        return accept.contains(MediaType.APPLICATION_JSON_VALUE) && !accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private HttpStatusCode status(Exception exception) {
        if (exception instanceof ResourceNotFoundException) {
            return HttpStatus.NOT_FOUND;
        }
        if (exception instanceof BusinessValidationException) {
            return HttpStatus.CONFLICT;
        }
        if (exception instanceof ResponseStatusException responseStatusException) {
            return responseStatusException.getStatusCode();
        }
        if (exception instanceof DataIntegrityViolationException) {
            return HttpStatus.CONFLICT;
        }
        return HttpStatus.BAD_REQUEST;
    }

    private String message(Exception exception) {
        if (exception instanceof DataIntegrityViolationException) {
            return "This resource is still referenced by another record";
        }
        if (exception instanceof TypeMismatchException) {
            return "Please enter a valid number";
        }
        if (exception instanceof BindException bindException) {
            return bindException.getBindingResult().getFieldErrors().stream()
                    .map(error -> error.getDefaultMessage())
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse("Please check the submitted form fields");
        }
        if (exception instanceof ResponseStatusException responseStatusException
                && responseStatusException.getReason() != null) {
            return responseStatusException.getReason();
        }
        if (exception instanceof ConstraintViolationException constraintViolationException) {
            return constraintViolationException.getConstraintViolations().stream()
                    .map(violation -> violation.getMessage())
                    .findFirst()
                    .orElse("The submitted value is invalid");
        }
        return exception.getMessage() == null ? "The request could not be completed" : exception.getMessage();
    }

    private String safeReferer(HttpServletRequest request) {
        String referer = request.getHeader("Referer");
        if (referer == null || referer.isBlank()) {
            return FALLBACK_LOCATION;
        }
        try {
            URI uri = URI.create(referer);
            if (uri.isAbsolute()) {
                URI current = URI.create(request.getRequestURL().toString());
                if (!Objects.equals(uri.getHost(), current.getHost()) || effectivePort(uri) != effectivePort(current)) {
                    return FALLBACK_LOCATION;
                }
                return pathAndQuery(uri);
            }
            if (uri.getRawPath() != null && uri.getRawPath().startsWith("/")
                    && !uri.getRawPath().startsWith("//")) {
                return pathAndQuery(uri);
            }
        } catch (IllegalArgumentException ignored) {
            return FALLBACK_LOCATION;
        }
        return FALLBACK_LOCATION;
    }

    private int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private String pathAndQuery(URI uri) {
        String path = uri.getRawPath() == null || uri.getRawPath().isBlank() ? FALLBACK_LOCATION : uri.getRawPath();
        return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
    }
}
