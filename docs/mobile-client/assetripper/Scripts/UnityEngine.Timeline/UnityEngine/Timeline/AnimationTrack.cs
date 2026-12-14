using System;
using System.Collections.Generic;
using UnityEngine.Animations;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

[Serializable]
[TrackClipType(typeof(AnimationPlayableAsset))]
[TrackClipType(typeof(AnimationClip))]
[TrackMediaType(TimelineAsset.MediaType.Animation)]
[SupportsChildTracks(typeof(AnimationTrack), 1)]
public class AnimationTrack : TrackAsset
{
	protected AnimationPlayableAsset m_AnimationPlayableAsset;

	protected TimelineClip m_FakeAnimClip;

	[SerializeField]
	private TimelineClip.ClipExtrapolation m_OpenClipPreExtrapolation = TimelineClip.ClipExtrapolation.None;

	[SerializeField]
	private TimelineClip.ClipExtrapolation m_OpenClipPostExtrapolation = TimelineClip.ClipExtrapolation.None;

	[SerializeField]
	private Vector3 m_OpenClipOffsetPosition = Vector3.zero;

	[SerializeField]
	private Quaternion m_OpenClipOffsetRotation = Quaternion.identity;

	[SerializeField]
	private double m_OpenClipTimeOffset;

	[SerializeField]
	private MatchTargetFields m_MatchTargetFields = MatchTargetFieldConstants.All;

	[SerializeField]
	private Vector3 m_Position = Vector3.zero;

	[SerializeField]
	private Quaternion m_Rotation = Quaternion.identity;

	[SerializeField]
	private bool m_ApplyOffsets;

	public Vector3 position
	{
		get
		{
			return m_Position;
		}
		set
		{
			m_Position = value;
		}
	}

	public Quaternion rotation
	{
		get
		{
			return m_Rotation;
		}
		set
		{
			m_Rotation = value;
		}
	}

	public bool applyOffsets
	{
		get
		{
			return m_ApplyOffsets;
		}
		set
		{
			m_ApplyOffsets = value;
		}
	}

	public MatchTargetFields matchTargetFields
	{
		get
		{
			return m_MatchTargetFields;
		}
		set
		{
			m_MatchTargetFields = value & MatchTargetFieldConstants.All;
		}
	}

	private bool compilableIsolated => !base.muted && (m_Clips.Count > 0 || (base.animClip != null && !base.animClip.empty));

	internal override bool compilable
	{
		get
		{
			if (compilableIsolated)
			{
				return true;
			}
			foreach (TrackAsset subTrack in base.subTracks)
			{
				if (subTrack.compilable)
				{
					return true;
				}
			}
			return false;
		}
	}

	public override IEnumerable<PlayableBinding> outputs
	{
		get
		{
			yield return new PlayableBinding
			{
				sourceObject = this,
				streamName = base.name,
				streamType = DataStreamType.Animation
			};
		}
	}

	public bool inClipMode => base.clips != null && base.clips.Length != 0;

	public Vector3 openClipOffsetPosition
	{
		get
		{
			return m_OpenClipOffsetPosition;
		}
		set
		{
			m_OpenClipOffsetPosition = value;
		}
	}

	public Quaternion openClipOffsetRotation
	{
		get
		{
			return m_OpenClipOffsetRotation;
		}
		set
		{
			m_OpenClipOffsetRotation = value;
		}
	}

	internal double openClipTimeOffset
	{
		get
		{
			return m_OpenClipTimeOffset;
		}
		set
		{
			m_OpenClipTimeOffset = value;
		}
	}

	public TimelineClip.ClipExtrapolation openClipPreExtrapolation
	{
		get
		{
			return m_OpenClipPreExtrapolation;
		}
		set
		{
			m_OpenClipPreExtrapolation = value;
		}
	}

	public TimelineClip.ClipExtrapolation openClipPostExtrapolation
	{
		get
		{
			return m_OpenClipPostExtrapolation;
		}
		set
		{
			m_OpenClipPostExtrapolation = value;
		}
	}

	[ContextMenu("Reset Offsets")]
	private void ResetOffsets()
	{
		m_Position = Vector3.zero;
		m_Rotation = Quaternion.identity;
		UpdateClipOffsets();
	}

	public TimelineClip CreateClip(AnimationClip clip)
	{
		if (clip == null)
		{
			return null;
		}
		TimelineClip timelineClip = CreateDefaultClip();
		AssignAnimationClip(timelineClip, clip);
		return timelineClip;
	}

	internal void UpdateClipOffsets()
	{
	}

	internal override void OnCreateClipFromAsset(Object asset, TimelineClip clip)
	{
		AnimationClip animationClip = asset as AnimationClip;
		if (animationClip != null)
		{
			if (animationClip.legacy)
			{
				throw new InvalidOperationException("Legacy Animation Clips are not supported");
			}
			AnimationPlayableAsset animationPlayableAsset = ScriptableObject.CreateInstance<AnimationPlayableAsset>();
			TimelineCreateUtilities.SaveAssetIntoObject(animationPlayableAsset, this);
			animationPlayableAsset.clip = animationClip;
			clip.asset = animationPlayableAsset;
			AssignAnimationClip(clip, animationClip);
		}
	}

	internal Playable CompileTrackPlayable(PlayableGraph graph, TrackAsset track, GameObject go, IntervalTree<RuntimeClipBase> tree)
	{
		AnimationMixerPlayable animationMixerPlayable = AnimationMixerPlayable.Create(graph, track.clips.Length);
		for (int i = 0; i < track.clips.Length; i++)
		{
			TimelineClip timelineClip = track.clips[i];
			PlayableAsset playableAsset = timelineClip.asset as PlayableAsset;
			if (playableAsset == null)
			{
				continue;
			}
			if (timelineClip.recordable)
			{
				AnimationPlayableAsset animationPlayableAsset = playableAsset as AnimationPlayableAsset;
				if (animationPlayableAsset != null)
				{
					animationPlayableAsset.removeStartOffset = !timelineClip.recordable;
				}
			}
			Playable playable = playableAsset.CreatePlayable(graph, go);
			RuntimeClip item = new RuntimeClip(timelineClip, playable, animationMixerPlayable);
			tree.Add(item);
			graph.Connect(playable, 0, animationMixerPlayable, i);
			animationMixerPlayable.SetInputWeight(i, 0f);
		}
		return ApplyTrackOffset(graph, animationMixerPlayable);
	}

	internal override Playable OnCreatePlayableGraph(PlayableGraph graph, GameObject go, IntervalTree<RuntimeClipBase> tree)
	{
		if (base.isSubTrack)
		{
			throw new InvalidOperationException("Nested animation tracks should never be asked to create a graph directly");
		}
		List<AnimationTrack> list = new List<AnimationTrack>();
		if (compilableIsolated)
		{
			list.Add(this);
		}
		for (int i = 0; i < base.subTracks.Count; i++)
		{
			AnimationTrack animationTrack = base.subTracks[i] as AnimationTrack;
			if (animationTrack != null && animationTrack.compilable)
			{
				list.Add(animationTrack);
			}
		}
		Playable playable = new Playable(graph.CreateAnimationMotionXToDeltaPlayable());
		Playable playable2 = CreateGroupMixer(graph, go, list.Count);
		graph.Connect(playable2, 0, playable, 0);
		playable.SetInputWeight(0, 1f);
		for (int j = 0; j < list.Count; j++)
		{
			Playable source = ((!list[j].inClipMode) ? list[j].CreateInfiniteTrackPlayable(graph, go, tree) : CompileTrackPlayable(graph, list[j], go, tree));
			graph.Connect(source, 0, playable2, j);
			playable2.SetInputWeight(j, (!list[j].inClipMode) ? 1 : 0);
		}
		return playable;
	}

	private Playable CreateGroupMixer(PlayableGraph graph, GameObject go, int inputCount)
	{
		return AnimationLayerMixerPlayable.Create(graph, inputCount);
	}

	private Playable CreateInfiniteTrackPlayable(PlayableGraph graph, GameObject go, IntervalTree<RuntimeClipBase> tree)
	{
		if (base.animClip == null)
		{
			return Playable.Null;
		}
		if (m_FakeAnimClip == null || m_AnimationPlayableAsset == null)
		{
			m_AnimationPlayableAsset = ScriptableObject.CreateInstance<AnimationPlayableAsset>();
			m_FakeAnimClip = new TimelineClip(null)
			{
				asset = m_AnimationPlayableAsset,
				displayName = "Animation Clip",
				timeScale = 1.0,
				start = 0.0,
				postExtrapolationMode = TimelineClip.ClipExtrapolation.Hold,
				preExtrapolationMode = TimelineClip.ClipExtrapolation.Hold
			};
			m_FakeAnimClip.SetPostExtrapolationTime(TimelineClip.kMaxTimeValue);
		}
		m_AnimationPlayableAsset.clip = base.animClip;
		m_AnimationPlayableAsset.position = m_OpenClipOffsetPosition;
		m_AnimationPlayableAsset.rotation = m_OpenClipOffsetRotation;
		m_AnimationPlayableAsset.removeStartOffset = false;
		m_FakeAnimClip.start = 0.0;
		m_FakeAnimClip.SetPreExtrapolationTime(0.0);
		m_FakeAnimClip.duration = base.animClip.length;
		AnimationMixerPlayable animationMixerPlayable = AnimationMixerPlayable.Create(graph, 1);
		Playable playable = m_AnimationPlayableAsset.CreatePlayable(graph, go);
		tree.Add(new RuntimeClip(m_FakeAnimClip, playable, animationMixerPlayable));
		graph.Connect(playable, 0, animationMixerPlayable, 0);
		animationMixerPlayable.SetInputWeight(0, 1f);
		return ApplyTrackOffset(graph, animationMixerPlayable);
	}

	private Playable ApplyTrackOffset(PlayableGraph graph, Playable root)
	{
		if (!m_ApplyOffsets)
		{
			return root;
		}
		AnimationOffsetPlayable animationOffsetPlayable = AnimationOffsetPlayable.Create(graph, m_Position, m_Rotation, 1);
		graph.Connect(root, 0, animationOffsetPlayable, 0);
		animationOffsetPlayable.SetInputWeight(0, 1f);
		return animationOffsetPlayable;
	}

	internal override void GetEvaluationTime(out double outStart, out double outDuration)
	{
		if (inClipMode)
		{
			base.GetEvaluationTime(out outStart, out outDuration);
			return;
		}
		outStart = 0.0;
		outDuration = TimelineClip.kMaxTimeValue;
	}

	internal override void GetSequenceTime(out double outStart, out double outDuration)
	{
		if (inClipMode)
		{
			base.GetSequenceTime(out outStart, out outDuration);
			return;
		}
		outStart = 0.0;
		outDuration = 0.0;
		if (base.animClip != null)
		{
			outDuration = base.animClip.length;
		}
	}

	private void AssignAnimationClip(TimelineClip clip, AnimationClip animClip)
	{
		if (clip != null && !(animClip == null))
		{
			if (animClip.legacy)
			{
				throw new InvalidOperationException("Legacy Animation Clips are not supported");
			}
			if (animClip.frameRate > 0f)
			{
				double num = Mathf.Round(animClip.length * animClip.frameRate);
				clip.duration = num / (double)animClip.frameRate;
			}
			else
			{
				clip.duration = animClip.length;
			}
			TimelineClip.ClipExtrapolation clipExtrapolation = TimelineClip.ClipExtrapolation.None;
			if (!base.isSubTrack)
			{
				clipExtrapolation = TimelineClip.ClipExtrapolation.Hold;
			}
			AnimationPlayableAsset animationPlayableAsset = clip.asset as AnimationPlayableAsset;
			if (animationPlayableAsset != null)
			{
				animationPlayableAsset.clip = animClip;
			}
			clip.underlyingAsset = animClip;
			clip.preExtrapolationMode = clipExtrapolation;
			clip.postExtrapolationMode = clipExtrapolation;
		}
	}

	public override void GatherProperties(PlayableDirector director, IPropertyCollector driver)
	{
		base.GatherProperties(director, driver);
	}
}
