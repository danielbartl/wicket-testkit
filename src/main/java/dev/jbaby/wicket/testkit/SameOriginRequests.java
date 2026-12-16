package dev.jbaby.wicket.testkit;

import java.util.ArrayList;
import java.util.Collections;
import org.apache.wicket.IRequestCycleProvider;
import org.apache.wicket.protocol.http.mock.MockHttpServletRequest;
import org.apache.wicket.request.cycle.IRequestCycleListener;
import org.apache.wicket.request.cycle.RequestCycle;
import org.apache.wicket.request.cycle.RequestCycleContext;
import org.apache.wicket.util.tester.WicketTester;

/// Makes every request of a tester say that it comes from the application's own pages, as a
/// browser's Fetch Metadata header does, unless the request says otherwise already.
///
/// The header has to be there before the application's request cycle listeners begin the
/// request: Wicket's `ResourceIsolationRequestCycleListener` records it in `onBeginRequest`, for a
/// request that signing in interrupts and resumes later. It must not be set earlier than that
/// either: WicketTester creates the cycle for its next request as soon as the last one is done,
/// and the test may still give that request a header of its own. So a listener of the cycle's
/// own, ahead of the application's, sets it as the request begins.
final class SameOriginRequests implements IRequestCycleProvider {

    /// Lower case: `MockHttpServletRequest.getHeader` matches names case-sensitively, unlike a
    /// servlet container, and Wicket's `FetchMetadataResourceIsolationPolicy` asks in lower case.
    static final String HEADER = "sec-fetch-site";

    private final IRequestCycleProvider delegate;

    private SameOriginRequests(IRequestCycleProvider delegate) {
        this.delegate = delegate;
    }

    /// Sets the header on every request of the tester from now on, once however often it is called.
    static void install(WicketTester tester) {
        var application = tester.getApplication();
        var provider = application.getRequestCycleProvider();
        if (!(provider instanceof SameOriginRequests)) {
            application.setRequestCycleProvider(new SameOriginRequests(provider));
            putFirst(tester.getRequestCycle());
        }
    }

    /// The cycles the application creates get the listener before the application adds its own.
    @Override
    public RequestCycle apply(RequestCycleContext context) {
        var cycle = delegate.apply(context);
        cycle.getListeners().add(new SetHeader());
        return cycle;
    }

    /// The cycle the tester prepared before the provider was wrapped has the application's
    /// listeners already, so the listener goes in front of them.
    private static void putFirst(RequestCycle cycle) {
        var listeners = cycle.getListeners();
        var others = new ArrayList<IRequestCycleListener>();
        listeners.forEach(others::add);
        others.forEach(listeners::remove);
        listeners.add(new SetHeader());
        others.forEach(listeners::add);
    }

    private static final class SetHeader implements IRequestCycleListener {

        @Override
        public void onBeginRequest(RequestCycle cycle) {
            if (cycle.getRequest().getContainerRequest() instanceof MockHttpServletRequest request
                && Collections.list(request.getHeaderNames()).stream().noneMatch(HEADER::equalsIgnoreCase)) {
                request.setHeader(HEADER, "same-origin");
            }
        }
    }
}
