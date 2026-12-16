package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.markup.html.WebPage;

/// The page of an order that doesn't exist: loading it throws the application's
/// `NotFoundException`, which the `MappingApplication` answers with 404.
public class MissingOrderPage extends WebPage {

    @Override
    protected void onInitialize() {
        super.onInitialize();
        throw new MappingApplication.NotFoundException("No order 9999");
    }
}
