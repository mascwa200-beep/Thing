# prompt.merge.v3 (DEV-24, U-20)

The text is in the engine (`ClusterMerge.PROMPT_V3`), pinned by its digest. It is `prompt.merge.v2` with three
changes, and a test holds that no other sentence differs.

1. The owner's ruling (U-20, "Same event"). The second prompt's "A roundup or digest of several stories is not the
   same event as any one of them." becomes, among the things that are one event: "A roundup or digest of several
   stories is the same event as a story in it: a report of one happening and a roundup that carries that happening
   are one event."
2. Its other half, among the things that are different events: "A roundup or digest is not the same event as a
   story it does not carry." These are not the owner's words. They say what "a story in it" leaves out, so that a
   digest of unrelated stories, joined to one of them, does not pull in the others.
3. The lead-up side. Added: "A lead-up comes before the thing it leads up to: a cluster that reports what is
   expected to follow a thing that has already happened is not the lead-up to that thing." And lead_up is null
   "when one cluster is a roundup or digest". On staging the second prompt named the side rightly in 4 of 18 live
   cases; most of the wrong ones took a report of what comes next for the lead-up.

Scored by `merge-v3` and `merge-live-v3`: the second prompt's pairs and labels with p144 and L207 relabelled "one
event" on the owner's word ("Relabel the two"), fixed before this prompt was written.

Not in it: outlets and article addresses for the judge. The golden sets hold headlines and times only.
