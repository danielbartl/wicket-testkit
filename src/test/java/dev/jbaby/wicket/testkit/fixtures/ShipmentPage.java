package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.MetaDataKey;
import org.apache.wicket.RestartResponseAtInterceptPageException;
import org.apache.wicket.Session;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.protocol.http.mock.MockHttpServletRequest;

/// A page of the `IsolatedApplication` that shows the `sec-fetch-site` header of the request
/// that rendered it or acted on it last:
///
/// ```
/// seen      Label, the header, or "none"
/// refresh   Link, reads the header again
/// recheck   AjaxLink, reads the header again and updates seen
/// note      Form, reads the header again when submitted
/// ship      Link, sends a visitor who hasn't signed in to the SignInPage first, then says "shipped"
/// ```
public class ShipmentPage extends WebPage {

    /// Whether the visitor has signed in on the `SignInPage`.
    public static final MetaDataKey<Boolean> SIGNED_IN = new MetaDataKey<>() {
    };

    private String seen = header();

    public ShipmentPage() {
        var label = new Label("seen", () -> seen);
        add(label.setOutputMarkupId(true));
        add(new Link<Void>("refresh") {
            @Override
            public void onClick() {
                seen = header();
            }
        });
        add(new AjaxLink<Void>("recheck") {
            @Override
            public void onClick(AjaxRequestTarget target) {
                seen = header();
                target.add(label);
            }
        });
        add(new Form<Void>("note") {
            @Override
            protected void onSubmit() {
                seen = header();
            }
        });
        add(new Link<Void>("ship") {
            @Override
            public void onClick() {
                if (!Boolean.TRUE.equals(Session.get().getMetaData(SIGNED_IN))) {
                    throw new RestartResponseAtInterceptPageException(SignInPage.class);
                }
                seen = "shipped";
            }
        });
    }

    private String header() {
        var value = ((MockHttpServletRequest) getRequest().getContainerRequest()).getHeader("sec-fetch-site");
        return value == null ? "none" : value;
    }
}
