package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.DefaultExceptionMapper;
import org.apache.wicket.Page;
import org.apache.wicket.mock.MockApplication;
import org.apache.wicket.request.IRequestHandler;
import org.apache.wicket.request.http.handler.ErrorCodeRequestHandler;

/// An application that, like many, answers a "not found" from its services with 404 through its
/// exception mapper, wherever the exception occurs in the cause chain. Its home page is the
/// `MissingOrderPage`.
public class MappingApplication extends MockApplication {

    /// What the application's services throw for a record that doesn't exist.
    public static class NotFoundException extends RuntimeException {

        public NotFoundException(String message) {
            super(message);
        }
    }

    @Override
    protected void init() {
        super.init();
        setExceptionMapperProvider(() -> new DefaultExceptionMapper() {
            @Override
            public IRequestHandler map(Exception exception) {
                for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                    if (cause instanceof NotFoundException) {
                        return new ErrorCodeRequestHandler(404);
                    }
                }
                return super.map(exception);
            }
        });
    }

    @Override
    public Class<? extends Page> getHomePage() {
        return MissingOrderPage.class;
    }
}
