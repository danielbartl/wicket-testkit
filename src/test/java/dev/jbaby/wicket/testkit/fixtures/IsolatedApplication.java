package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.Page;
import org.apache.wicket.mock.MockApplication;
import org.apache.wicket.protocol.http.ResourceIsolationRequestCycleListener;

/// An application that, like many behind Spring Security, installs Wicket's resource isolation
/// check: it refuses a click, a submit or an Ajax request that says nothing about where it comes
/// from. Its home page is the `ShipmentPage`.
public class IsolatedApplication extends MockApplication {

    @Override
    protected void init() {
        super.init();
        getRequestCycleListeners().add(new ResourceIsolationRequestCycleListener());
    }

    @Override
    public Class<? extends Page> getHomePage() {
        return ShipmentPage.class;
    }
}
