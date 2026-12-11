package dev.jbaby.wicket.testkit.fixtures;

import java.io.Serializable;
import org.apache.wicket.feedback.FencedFeedbackPanel;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.link.Link;
import org.apache.wicket.markup.html.panel.FeedbackPanel;
import org.apache.wicket.model.Model;

/// A page with feedback messages at different levels:
///
/// ```
/// feedback         FeedbackPanel
/// saved            Link: says "Order saved." as info
/// savedAsError     Link: says "Order saved." as an error
/// savedAndFailed   Link: says "Order saved." as info and "Payment failed." as an error
/// blocked          Link: says "Payment failed." as an error, and "Customer is blocked." as an
///                  error of customer, inside order
/// order            Form
///   fenced         FencedFeedbackPanel, fenced by order
///   customer       TextField
/// ```
public class FeedbackPage extends WebPage {

    public FeedbackPage() {
        add(new FeedbackPanel("feedback"));

        var order = new Form<Void>("order");
        var customer = new TextField<>("customer", Model.of(""));
        order.add(new FencedFeedbackPanel("fenced", order), customer);
        add(order);

        add(link("saved", () -> info("Order saved.")));
        add(link("savedAsError", () -> error("Order saved.")));
        add(link("savedAndFailed", () -> {
            info("Order saved.");
            error("Payment failed.");
        }));
        add(link("blocked", () -> {
            error("Payment failed.");
            customer.error("Customer is blocked.");
        }));
    }

    /// What a link does, serializable as the page is.
    private interface Action extends Serializable {
        void run();
    }

    private static Link<Void> link(String id, Action onClick) {
        return new Link<>(id) {
            @Override
            public void onClick() {
                onClick.run();
            }
        };
    }
}
