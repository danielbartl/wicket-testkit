package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.WicketTestkit.delegateAndGet;
import static dev.jbaby.wicket.testkit.WicketTestkit.prefix;

import dev.jbaby.wicket.testkit.locator.Locator;
import dev.jbaby.wicket.testkit.locator.Words;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.wicket.Component;
import org.apache.wicket.MetaDataKey;
import org.apache.wicket.ajax.AjaxEventBehavior;
import org.apache.wicket.ajax.form.AjaxFormComponentUpdatingBehavior;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.ajax.markup.html.form.AjaxSubmitLink;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.FormComponent;
import org.apache.wicket.markup.html.form.IFormSubmittingComponent;
import org.apache.wicket.util.tester.FormTester;
import org.apache.wicket.util.tester.WicketTester;
import org.apache.wicket.util.tester.WicketTesterHelper;

/// FormTester writes to one shared request. WicketTester also uses those parameters
/// when a page action submits a form or updates a field without opening a helper.
final class PendingForms {

    private static final MetaDataKey<PendingForms> KEY = new MetaDataKey<>() {};

    private final WicketTester tester;
    private final Object request;
    private final Map<Form<?>, FormHelper> helpers = new IdentityHashMap<>();
    private final Map<String, Owner> owners = new HashMap<>();

    private record Owner(Form<?> form, Component component) {
    }

    private PendingForms(WicketTester tester) {
        this.tester = tester;
        this.request = tester.getRequest();
    }

    /// The cycle is short-lived, whereas WicketTester keeps old requests in its history.
    /// All wrappers of the same tester see the same helpers until the request changes.
    static PendingForms of(WicketTester tester) {
        var cycle = tester.getRequestCycle();
        var pending = cycle.getMetaData(KEY);
        if (pending == null || pending.request != tester.getRequest()) {
            pending = new PendingForms(tester);
            cycle.setMetaData(KEY, pending);
        }
        return pending;
    }

    FormHelper open(@SuppressWarnings("rawtypes") Locator<? extends Form> locator, Form<?> form) {
        var current = helpers.get(form);
        if (current != null) {
            return current;
        }
        var inputs = inputsOf(locator, form, form);
        inputs.forEach((name, component) -> checkOwner(locator, form, name, component, true));
        var formTester = delegateAndGet(locator, form, () -> tester.newFormTester(form.getPageRelativePath()));
        var helper = new FormHelper(tester, locator, form, formTester);
        helpers.put(form, helper);
        inputs.forEach((name, component) -> owners.putIfAbsent(name, new Owner(form, component)));
        return helper;
    }

    /// A field can become usable or change its input name after the helper opens.
    void reserveInput(Locator<?> locator, Form<?> form, FormComponent<?> field) {
        var name = field.getInputName();
        checkOwner(locator, field, name, field, false);
        owners.putIfAbsent(name, new Owner(form, field));
    }

    void checkSubmit(Locator<?> locator, Component action, Form<?> form) {
        if (form != null) {
            checkSubmission(locator, action, form, Input.CURRENT);
        }
    }

    /// Unlike executeAjaxEvent, clickLink writes the link's input name and executes only
    /// its first click behavior. A custom behavior can submit a different form.
    void checkAjaxSubmitLink(Locator<?> locator, AjaxSubmitLink link) {
        var behavior = WicketTesterHelper.findAjaxEventBehavior(link, "click");
        if (!(behavior instanceof AjaxFormSubmitBehavior submit)) {
            throw new AssertionError(prefix(locator, link) + "expected an Ajax form submit behavior for click");
        }
        checkSubmission(locator, link, submit.getForm(), Input.CURRENT,
            link.getInputName(), Form.getRootFormRelativeId(link));
    }

    /// A combined edit supplies the triggering field's value before dispatch. Later
    /// behaviors start fresh and cannot rely on parameters in the current request.
    enum Input { CURRENT, AFTER_EDIT, FRESH }

    void checkAjax(Locator<?> locator, Component action, AjaxEventBehavior behavior, Input input) {
        if (behavior instanceof AjaxFormSubmitBehavior submit) {
            checkSubmission(locator, action, submit.getForm(), input, Form.getRootFormRelativeId(action));
        } else if (input != Input.FRESH && behavior instanceof AjaxFormComponentUpdatingBehavior update
                && action instanceof FormComponent<?> field && (input == Input.AFTER_EDIT || !owners.isEmpty())) {
            checkUpdate(locator, field, update, input);
        }
    }

    /// The root calls inputChanged even on fields outside the submitted nested form.
    /// Rebuild the inventory at dispatch time because fields can become visible or enabled
    /// after a helper was opened. Only the helper's own subtree was initialized on open.
    private void checkSubmission(Locator<?> locator, Component action, Form<?> form, Input input,
            String... markers) {
        var inputs = inputsOf(locator, action, form.getRootForm());
        for (var marker : markers) {
            // executeBehavior writes "marked" only if the name is absent after
            // serialization. A field triggering its own submit can receive that value.
            // AFTER_EDIT supplies the value. For FRESH, earlier behaviors can still
            // change the model, so wait for the CURRENT check just before dispatch.
            if (input == Input.CURRENT && inputs.get(marker) == action && action instanceof FormComponent<?> field
                    && !(field instanceof IFormSubmittingComponent) && !suppliesValue(form, field, marker)) {
                throw new AssertionError(prefix(locator, action) + "input " + Words.value(marker)
                    + " would receive the Ajax submit marker instead of a field value.");
            }
            add(inputs, locator, action, marker, action);
        }
        if (input != Input.FRESH) {
            inputs.forEach((name, component) -> checkOwner(locator, action, name, component, false));
        }
    }

    private boolean suppliesValue(Form<?> form, FormComponent<?> field, String name) {
        return tester.getRequest().getPostParameters().getParameterNames().contains(name)
            || (form.contains(field, true) && FormTester.getInputValue(field).length > 0);
    }

    private void checkUpdate(Locator<?> locator, FormComponent<?> field, AjaxFormComponentUpdatingBehavior update,
            Input input) {
        var fieldName = field.getInputName();
        checkOwner(locator, field, fieldName, field, false);
        // Include the upcoming edit without reserving its name if validation fails.
        SharedInput conflict = FormComponent.visitFormComponentsPostOrder(field, (child, visit) -> {
            if (child == field) {
                return;
            }
            var name = child.getInputName();
            if (input == Input.AFTER_EDIT && fieldName.equals(name)) {
                visit.stop(new SharedInput(name, field, child));
            } else {
                var owner = owners.get(name);
                if (owner != null && owner.component() != child) {
                    visit.stop(new SharedInput(name, owner.component(), child));
                }
            }
        });
        if (conflict != null && updatesChildren(locator, field, update)) {
            throw conflict.failure(locator, field);
        }
    }

    /// Wicket 11 exposes the opt-out from recursive updates only through this protected hook.
    private static boolean updatesChildren(Locator<?> locator, FormComponent<?> field,
            AjaxFormComponentUpdatingBehavior update) {
        try {
            var type = AjaxFormComponentUpdatingBehavior.class;
            var lookup = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
            var method = lookup.findVirtual(type, "updateInnerComponents", MethodType.methodType(boolean.class));
            return (boolean) method.invokeExact(update);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new AssertionError(prefix(locator, field)
                + "cannot check AjaxFormComponentUpdatingBehavior.updateInnerComponents", failure);
        }
    }

    /// Check the whole form before creating a FormTester or writing a submit marker.
    private static Map<String, Component> inputsOf(Locator<?> locator, Component action, Form<?> form) {
        var inputs = new LinkedHashMap<String, Component>();
        form.visitFormComponents((field, visit) -> {
            if (!(field instanceof IFormSubmittingComponent) && field.isVisibleInHierarchy()
                    && field.isEnabledInHierarchy()) {
                add(inputs, locator, action, field.getInputName(), field);
            }
        });
        // Form.findSubmitter looks across the entire page, including external links.
        // Nested forms share their root's markers, including image button coordinates.
        var root = form.getRootForm();
        root.getPage().visitChildren(IFormSubmittingComponent.class, (child, visit) -> {
            var submitter = (IFormSubmittingComponent) child;
            var target = submitter.getForm();
            if (target != null && target.getRootForm() == root) {
                var name = submitter.getInputName();
                add(inputs, locator, action, name, child);
                add(inputs, locator, action, name + ".x", child);
            }
        });
        return inputs;
    }

    private static void add(Map<String, Component> inputs, Locator<?> locator, Component action,
            String name, Component owner) {
        var other = inputs.putIfAbsent(name, owner);
        if (other != null && other != owner) {
            throw new SharedInput(name, other, owner).failure(locator, action);
        }
    }

    private record SharedInput(String name, Component first, Component second) {
        AssertionError failure(Locator<?> locator, Component action) {
            return new AssertionError(prefix(locator, action) + "input " + Words.value(name) + " is shared by "
                + first.getPageRelativePath() + " and " + second.getPageRelativePath()
                + ". Give the components distinct input names.");
        }
    }

    /// A page action may consume a prepared field, but a second FormTester would overwrite it.
    /// Two nested helpers can reserve the very same submitter without writing any input.
    private void checkOwner(Locator<?> locator, Component action, String name, Component component,
            boolean initializing) {
        var other = owners.get(name);
        if (other == null || (other.component() == component
                && (!initializing || component instanceof IFormSubmittingComponent))) {
            return;
        }
        throw new AssertionError(prefix(locator, action) + "input " + Words.value(name) + " at "
            + component.getPageRelativePath() + " is shared with " + other.component().getPageRelativePath()
            + " in the form at " + other.form().getPageRelativePath() + ". Submit one form per request.");
    }
}
