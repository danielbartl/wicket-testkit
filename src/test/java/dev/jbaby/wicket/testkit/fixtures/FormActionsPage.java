package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.form.AjaxFormComponentUpdatingBehavior;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.ajax.markup.html.AjaxLink;
import org.apache.wicket.ajax.markup.html.form.AjaxSubmitLink;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.SubmitLink;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.model.Model;

/// Two forms with the same field id and external links to submit the search form.
public class FormActionsPage extends WebPage {

    public FormActionsPage() {
        var order = new Form<Void>("order");
        order.add(new TextField<>("customer", Model.of("ACME")));
        var search = new Form<Void>("search");
        var customer = new TextField<>("customer", Model.of("Bob"));
        customer.add(AjaxFormComponentUpdatingBehavior.onUpdate("change", target -> {}));
        search.add(customer);
        add(order, search, new SubmitLink("send", search), new AjaxSubmitLink("find", search) {});
        var link = new AjaxLink<Void>("refresh") {
            @Override
            public void onClick(AjaxRequestTarget target) {
            }
        };
        add(link.add(new AjaxFormSubmitBehavior(search, "click") {}));
    }
}
