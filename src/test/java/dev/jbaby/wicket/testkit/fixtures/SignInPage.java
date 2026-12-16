package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.Session;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.form.Form;

/// The page the `ShipmentPage` sends a visitor to before it ships. Submitting its form signs the
/// visitor in and takes them back to where they came from.
///
/// ```
/// signIn    Form
/// ```
public class SignInPage extends WebPage {

    public SignInPage() {
        add(new Form<Void>("signIn") {
            @Override
            protected void onSubmit() {
                Session.get().bind();
                Session.get().setMetaData(ShipmentPage.SIGNED_IN, true);
                continueToOriginalDestination();
            }
        });
    }
}
